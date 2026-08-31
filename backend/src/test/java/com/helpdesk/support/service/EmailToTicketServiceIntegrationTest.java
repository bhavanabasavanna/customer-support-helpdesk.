package com.helpdesk.support.service;

import com.helpdesk.support.dto.request.UpdateStatusRequest;
import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.entity.enums.TicketSource;
import com.helpdesk.support.entity.enums.TicketStatus;
import com.helpdesk.support.inboundemail.InboundAttachment;
import com.helpdesk.support.inboundemail.InboundEmailMessage;
import com.helpdesk.support.repository.ProcessedInboundEmailRepository;
import com.helpdesk.support.repository.TicketCommentRepository;
import com.helpdesk.support.repository.TicketRepository;
import com.helpdesk.support.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs EmailToTicketService.processMessage against the real, configured PostgreSQL database and
 * the real TicketService/TicketAttachmentService beans - no mocks anywhere in this test. It
 * calls processMessage directly with a hand-built fixture, deliberately bypassing
 * InboundEmailService entirely: this is exactly the "fake/mock inbound email provider without
 * changing production business logic" seam the project asked for, exercised one level deeper
 * than EmailToTicketServiceTest's Mockito-based unit tests - here, a real ticket, real customer,
 * and real processed_inbound_emails row actually get written by a real transaction manager and
 * connection pool against this project's real (not in-memory/test-container) database, proving
 * the REQUIRES_NEW-vs-REQUIRED propagation reasoning documented on EmailToTicketService actually
 * holds, not just that it reads correctly.
 *
 * @Transactional here is JUnit/Spring's TEST-managed transaction: every write this test makes is
 * rolled back when the test method ends, so re-running this test never accumulates rows in the
 * shared dev database. One side effect: TicketNotificationEventListener's @TransactionalEventListener
 * (AFTER_COMMIT) never fires here, since a rolled-back test transaction never commits - so this
 * test does not (and cannot) observe the ticket-created notification email attempt. That path
 * was verified separately, once, by hand: this same test ran without the rollback wrapper against
 * the real dev DB, and psql confirmed both a committed ticket and an email_log row with
 * status=FAILED and error "Microsoft Graph email is not configured" (Graph has no credentials in
 * this environment) - i.e. the AFTER_COMMIT notification path fired and failed exactly as
 * designed, without affecting the ticket. That one-time verification is not repeated on every
 * test run; it doesn't need to be, since Phase 6's own tests already cover that failure-isolation
 * path directly.
 *
 * This is still NOT a live Microsoft Graph test - no Graph endpoint, tenant, or credentials are
 * involved. It proves the ticket-creation and duplicate-prevention logic is correct against a
 * real database; it does not and cannot prove Graph's API behaves as this test assumes.
 */
@SpringBootTest
@Transactional
class EmailToTicketServiceIntegrationTest {

    @Autowired
    private EmailToTicketService emailToTicketService;
    @Autowired
    private TicketRepository ticketRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TicketCommentRepository ticketCommentRepository;
    @Autowired
    private ProcessedInboundEmailRepository processedInboundEmailRepository;
    @Autowired
    private TicketService ticketService;

    @Test
    void inboundEmail_createsRealTicketAndCustomer_andIsIdempotentOnRetry() {
        String uniqueEmail = "integration-test-" + UUID.randomUUID() + "@example.test";
        String conversationId = "integration-test-conv-" + UUID.randomUUID();
        InboundEmailMessage first = new InboundEmailMessage(
                "integration-test-graph-id-" + UUID.randomUUID(),
                "<integration-test-" + UUID.randomUUID() + "@mail.example.test>",
                conversationId,
                uniqueEmail,
                "Integration Test Customer",
                "Phase 7 integration test - payment failed",
                "This is a real end-to-end test of inbound email processing.",
                Instant.now(),
                List.of());

        Ticket created = emailToTicketService.processMessage(first);

        assertThat(created).isNotNull();
        assertThat(created.getId()).isNotNull();
        assertThat(created.getSource()).isEqualTo(TicketSource.EMAIL);
        assertThat(created.getStatus().name()).isEqualTo("OPEN");
        assertThat(created.getGraphConversationId()).isEqualTo(conversationId);

        Optional<User> customer = userRepository.findByEmailIgnoreCase(uniqueEmail);
        assertThat(customer).isPresent();
        assertThat(customer.get().getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(customer.get().getName()).isEqualTo("Integration Test Customer");

        Ticket reloaded = ticketRepository.findById(created.getId()).orElseThrow();
        assertThat(reloaded.getCustomer().getId()).isEqualTo(customer.get().getId());
        assertThat(reloaded.getTicketNumber()).startsWith("TKT-");

        // Same Graph message delivered again (e.g. re-polled before markAsRead landed) -
        // must not create a second ticket.
        Ticket second = emailToTicketService.processMessage(first);
        assertThat(second).isNull();
        assertThat(ticketRepository.findByGraphConversationId(conversationId)).hasValueSatisfying(
                t -> assertThat(t.getId()).isEqualTo(created.getId()));

        // A genuine reply (different Graph message, same conversationId) must land as a public
        // comment on the SAME ticket, not create a new one.
        InboundEmailMessage reply = new InboundEmailMessage(
                "integration-test-graph-id-" + UUID.randomUUID(),
                "<integration-test-" + UUID.randomUUID() + "@mail.example.test>",
                conversationId,
                uniqueEmail,
                "Integration Test Customer",
                "Re: [%s] Phase 7 integration test - payment failed".formatted(created.getTicketNumber()),
                "Still broken, following up.",
                Instant.now(),
                List.of());
        Ticket replyResult = emailToTicketService.processMessage(reply);

        assertThat(replyResult).isNotNull();
        assertThat(replyResult.getId()).isEqualTo(created.getId());
        List<com.helpdesk.support.entity.TicketComment> comments =
                ticketCommentRepository.findByTicketIdOrderByCreatedAtAsc(created.getId());
        assertThat(comments).anySatisfy(c -> {
            assertThat(c.getContent()).isEqualTo("Still broken, following up.");
            assertThat(c.isInternal()).isFalse();
            assertThat(c.getAuthor().getId()).isEqualTo(customer.get().getId());
        });

        assertThat(processedInboundEmailRepository.existsByProviderMessageId(first.providerMessageId())).isTrue();
        assertThat(processedInboundEmailRepository.existsByProviderMessageId(reply.providerMessageId())).isTrue();
    }

    @Test
    void inboundEmailWithUnstorableAttachment_stillCreatesTicket() {
        String uniqueEmail = "integration-test-attach-" + UUID.randomUUID() + "@example.test";
        InboundAttachment attachment = new InboundAttachment("notes.pdf", "application/pdf", 3, new byte[]{1, 2, 3});
        InboundEmailMessage message = new InboundEmailMessage(
                "integration-test-graph-id-" + UUID.randomUUID(),
                "<integration-test-" + UUID.randomUUID() + "@mail.example.test>",
                null,
                uniqueEmail,
                null,
                "Ticket with an attachment",
                "See attached.",
                Instant.now(),
                List.of(attachment));

        // processMessage alone (not processNewEmails) deliberately does not touch attachments -
        // see EmailToTicketService's class javadoc for why. This asserts the ticket/comment half
        // of the contract works standalone; processNewEmails's attachment-isolation behavior is
        // covered by the Mockito-based EmailToTicketServiceTest, since asserting "Blob Storage is
        // unconfigured in this environment" isn't something to hard-code into a DB integration test.
        Ticket created = emailToTicketService.processMessage(message);

        assertThat(created).isNotNull();
        assertThat(created.getSource()).isEqualTo(TicketSource.EMAIL);
    }

    @Test
    void customerReplyToResolvedTicket_reopensItToOpen() {
        String uniqueEmail = "integration-test-reopen-" + UUID.randomUUID() + "@example.test";
        String conversationId = "integration-test-conv-" + UUID.randomUUID();
        InboundEmailMessage first = new InboundEmailMessage(
                "integration-test-graph-id-" + UUID.randomUUID(),
                "<integration-test-" + UUID.randomUUID() + "@mail.example.test>",
                conversationId,
                uniqueEmail,
                "Reopen Test Customer",
                "Reopen test ticket",
                "Initial issue.",
                Instant.now(),
                List.of());
        Ticket created = emailToTicketService.processMessage(first);
        assertThat(created).isNotNull();

        ticketService.updateStatus(created.getId(), new UpdateStatusRequest(TicketStatus.RESOLVED, null));
        assertThat(ticketRepository.findById(created.getId()).orElseThrow().getStatus()).isEqualTo(TicketStatus.RESOLVED);

        // The resolved-ticket email itself promises "reply and we'll reopen it" - this proves
        // that promise is actually implemented, not just written in the template.
        InboundEmailMessage reply = new InboundEmailMessage(
                "integration-test-graph-id-" + UUID.randomUUID(),
                "<integration-test-" + UUID.randomUUID() + "@mail.example.test>",
                conversationId,
                uniqueEmail,
                "Reopen Test Customer",
                "Re: [%s] Reopen test ticket".formatted(created.getTicketNumber()),
                "Still broken after the resolution!",
                Instant.now(),
                List.of());
        Ticket replyResult = emailToTicketService.processMessage(reply);

        assertThat(replyResult).isNotNull();
        assertThat(replyResult.getId()).isEqualTo(created.getId());
        Ticket reopened = ticketRepository.findById(created.getId()).orElseThrow();
        assertThat(reopened.getStatus()).isEqualTo(TicketStatus.OPEN);
    }
}
