package com.helpdesk.support.service;

import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.CorrelationMatchType;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.inboundemail.InboundAttachment;
import com.helpdesk.support.inboundemail.InboundEmailMessage;
import com.helpdesk.support.inboundemail.InboundEmailService;
import com.helpdesk.support.repository.ProcessedInboundEmailRepository;
import com.helpdesk.support.repository.TicketRepository;
import com.helpdesk.support.storage.StorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the inbound-email business logic, run entirely against
 * {@link InboundEmailMessage} fixtures with every dependency mocked - no real or fake mailbox,
 * no Graph credentials, no Spring context. This is the "mocked/local verification" the project
 * explicitly distinguishes from a live Microsoft Graph test (see MicrosoftGraphInboundEmailServiceTest
 * for the HTTP-shape-level mocked verification, and docs/inbound-email.md for what a real,
 * credentialed test against an actual Exchange Online mailbox would additionally require).
 *
 * Customer find-or-create is stubbed directly on UserService (not UserRepository) - that logic
 * is now shared with TicketService's manual-ticket-creation path and tested once, on its own,
 * in UserServiceTest. Summarization ({@link EmailSummaryService}) and same-issue correlation
 * ({@link TicketCorrelationService}) are also mocked here - their own algorithms are tested in
 * DeterministicEmailSummaryServiceTest and TicketCorrelationServiceTest respectively; the tests
 * below only verify that EmailToTicketService WIRES them correctly (calls the right TicketService
 * method with the right arguments for each correlation outcome).
 */
@ExtendWith(MockitoExtension.class)
class EmailToTicketServiceTest {

    private final InboundEmailService inboundEmailService = mock(InboundEmailService.class);
    private final TicketRepository ticketRepository = mock(TicketRepository.class);
    private final UserService userService = mock(UserService.class);
    private final ProcessedInboundEmailRepository processedInboundEmailRepository = mock(ProcessedInboundEmailRepository.class);
    private final TicketService ticketService = mock(TicketService.class);
    private final TicketAttachmentService ticketAttachmentService = mock(TicketAttachmentService.class);
    private final EmailSummaryService emailSummaryService = mock(EmailSummaryService.class);
    private final TicketCorrelationService ticketCorrelationService = mock(TicketCorrelationService.class);

    private final EmailToTicketService service = new EmailToTicketService(
            inboundEmailService, ticketRepository, userService, processedInboundEmailRepository,
            ticketService, ticketAttachmentService, emailSummaryService, ticketCorrelationService,
            "messaging-digest-noreply@linkedin.com");

    /**
     * Default: the summarizer echoes the raw body back unchanged, and correlation finds nothing -
     * i.e. every pre-existing test behaves exactly as it did before Parts 2/3 existed, unless a
     * test below explicitly stubs something different.
     */
    @BeforeEach
    void setUpDefaults() {
        lenient().when(emailSummaryService.summarize(anyString(), anyString())).thenAnswer(inv -> inv.getArgument(1));
        lenient().when(ticketCorrelationService.correlate(anyString(), anyString())).thenReturn(CorrelationResult.noMatch());
    }

    @Test
    void newCustomerEmail_createsNewCustomerAndNewTicket() {
        InboundEmailMessage message = fixture("graph-1", "msg-1", null, "Payment failed", "It broke",
                "new.customer@example.com", "New Customer", List.of());

        User savedCustomer = customer(42L, "new.customer@example.com", "New Customer");
        when(userService.findOrCreateCustomer("new.customer@example.com", "New Customer")).thenReturn(savedCustomer);
        Ticket createdTicket = ticket(100L);
        when(ticketService.createTicketFromEmail(eq(savedCustomer), eq("Payment failed"), eq("It broke"), eq("It broke"),
                eq("graph-1"), isNull(), isNull(), eq("New Customer"))).thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(100L)).thenReturn(createdTicket);

        Ticket result = service.processMessage(message);

        assertThat(result).isSameAs(createdTicket);
        verify(ticketService).createTicketFromEmail(savedCustomer, "Payment failed", "It broke", "It broke", "graph-1", null, null, "New Customer");
        verify(ticketService, never()).addComment(anyLong(), any());
        ArgumentCaptor<com.helpdesk.support.entity.ProcessedInboundEmail> captor =
                ArgumentCaptor.forClass(com.helpdesk.support.entity.ProcessedInboundEmail.class);
        verify(processedInboundEmailRepository).save(captor.capture());
        assertThat(captor.getValue().getProviderMessageId()).isEqualTo("graph-1");
        assertThat(captor.getValue().getInternetMessageId()).isEqualTo("msg-1");
    }

    @Test
    void knownCustomerEmail_reusesExistingCustomer_stillCreatesNewTicket() {
        User existing = customer(7L, "known@example.com", "Known Customer");
        InboundEmailMessage message = fixture("graph-2", "msg-2", null, "Need help", "details",
                "known@example.com", "Known Customer", List.of());

        when(userService.findOrCreateCustomer("known@example.com", "Known Customer")).thenReturn(existing);
        Ticket createdTicket = ticket(101L);
        when(ticketService.createTicketFromEmail(existing, "Need help", "details", "details", "graph-2", null, null, "Known Customer"))
                .thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(101L)).thenReturn(createdTicket);

        service.processMessage(message);

        verify(ticketService).createTicketFromEmail(existing, "Need help", "details", "details", "graph-2", null, null, "Known Customer");
    }

    @Test
    void sameGraphMessageProcessedTwice_onlyCreatesOneTicket() {
        InboundEmailMessage message = fixture("graph-4", "msg-4", null, "Subj", "body",
                "twice@example.com", null, List.of());
        when(processedInboundEmailRepository.existsByInternetMessageId("msg-4")).thenReturn(false, true);
        User newCustomer = customer(9L, "twice@example.com", "Twice");
        when(userService.findOrCreateCustomer(eq("twice@example.com"), any())).thenReturn(newCustomer);
        Ticket createdTicket = ticket(102L);
        when(ticketService.createTicketFromEmail(eq(newCustomer), anyString(), anyString(), anyString(), anyString(), isNull(), isNull(), isNull()))
                .thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(102L)).thenReturn(createdTicket);

        Ticket first = service.processMessage(message);
        Ticket second = service.processMessage(message);

        assertThat(first).isSameAs(createdTicket);
        assertThat(second).isNull();
        verify(ticketService, times(1)).createTicketFromEmail(any(), any(), any(), any(), any(), any(), any(), any());
        verify(processedInboundEmailRepository, times(1)).save(any());
    }

    @Test
    void replyWithMatchingConversationId_appendsCommentToExistingTicket_neverCreatesNewTicket() {
        User existingCustomer = customer(3L, "cust@example.com", "Cust");
        Ticket existingTicket = ticket(55L);
        existingTicket.setCustomer(existingCustomer);
        when(ticketRepository.findByGraphConversationId("conv-123")).thenReturn(Optional.of(existingTicket));
        when(userService.findOrCreateCustomer("cust@example.com", "Cust")).thenReturn(existingCustomer);
        when(ticketRepository.getReferenceById(55L)).thenReturn(existingTicket);

        InboundEmailMessage reply = fixture("graph-5", "msg-5", "conv-123",
                "Re: [TKT-000055] Payment failed", "Still broken", "cust@example.com", "Cust", List.of());

        Ticket result = service.processMessage(reply);

        assertThat(result).isSameAs(existingTicket);
        verify(ticketService, never()).createTicketFromEmail(any(), any(), any(), any(), any(), any(), any(), any());
        verify(ticketService, never()).addComment(anyLong(), any());
        verify(ticketService).recordInboundEmailMessage(55L, existingCustomer, "Still broken", "graph-5", "conv-123", "Cust");
        // Thread-matched replies are the highest-confidence scenario, decided entirely upstream -
        // correlation must never even be consulted for them.
        verifyNoInteractions(ticketCorrelationService);
    }

    @Test
    void unknownTicketReferenceInSubject_fallsBackToNewTicket_doesNotThrow() {
        when(ticketRepository.findByTicketNumber("TKT-999999")).thenReturn(Optional.empty());
        InboundEmailMessage message = fixture("graph-6", "msg-6", null,
                "Re: [TKT-999999] Old thing", "body", "someone@example.com", null, List.of());
        User newCustomer = customer(11L, "someone@example.com", "Someone");
        when(userService.findOrCreateCustomer(eq("someone@example.com"), any())).thenReturn(newCustomer);
        Ticket createdTicket = ticket(200L);
        when(ticketService.createTicketFromEmail(eq(newCustomer), anyString(), anyString(), anyString(), anyString(), isNull(), isNull(), isNull()))
                .thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(200L)).thenReturn(createdTicket);

        Ticket result = service.processMessage(message);

        assertThat(result).isSameAs(createdTicket);
        verify(ticketService, never()).addComment(anyLong(), any());
    }

    @Test
    void spoofedTicketReference_senderMismatch_doesNotLeakIntoSomeoneElsesTicket() {
        User victim = customer(5L, "victim@example.com", "Victim");
        Ticket victimTicket = ticket(77L);
        victimTicket.setCustomer(victim);
        when(ticketRepository.findByTicketNumber("TKT-000077")).thenReturn(Optional.of(victimTicket));
        InboundEmailMessage message = fixture("graph-7", "msg-7", null,
                "Re: [TKT-000077] Something", "unrelated content from a stranger", "attacker@example.com", null, List.of());
        User attacker = customer(12L, "attacker@example.com", "Attacker");
        when(userService.findOrCreateCustomer(eq("attacker@example.com"), any())).thenReturn(attacker);
        Ticket newTicket = ticket(201L);
        when(ticketService.createTicketFromEmail(eq(attacker), anyString(), anyString(), anyString(), anyString(), isNull(), isNull(), isNull()))
                .thenReturn(newTicket);
        when(ticketRepository.getReferenceById(201L)).thenReturn(newTicket);

        Ticket result = service.processMessage(message);

        assertThat(result).isSameAs(newTicket);
        verify(ticketService, never()).addComment(eq(77L), any());
    }

    @Test
    void missingSenderAddress_isRejectedAsMalformed_touchesNothing() {
        InboundEmailMessage message = fixture("graph-8", "msg-8", null, "Subj", "body", "", null, List.of());

        assertThatThrownBy(() -> service.processMessage(message))
                .isInstanceOf(EmailToTicketService.MalformedInboundEmailException.class);

        verifyNoInteractions(ticketService, ticketAttachmentService, processedInboundEmailRepository,
                emailSummaryService, ticketCorrelationService);
    }

    @Test
    void processNewEmails_malformedMessage_marksProcessedSoItIsNotRetriedForever() {
        InboundEmailMessage malformed = fixture("graph-9", "msg-9", null, "Subj", "body", "not-an-email", null, List.of());
        when(inboundEmailService.fetchNewMessages()).thenReturn(List.of(malformed));

        EmailPollResult result = service.processNewEmails();

        assertThat(result.processed()).isZero();
        assertThat(result.skipped()).isEqualTo(1);
        verify(inboundEmailService).markProcessed(malformed);
    }

    @Test
    void processNewEmails_attachmentStorageFailure_stillCreatesTicketAndMarksProcessed() {
        InboundAttachment attachment = new InboundAttachment("invoice.pdf", "application/pdf", 1024, new byte[]{1, 2, 3});
        InboundEmailMessage message = fixture("graph-10", "msg-10", null, "Subj", "body",
                "cust2@example.com", null, List.of(attachment));
        when(inboundEmailService.fetchNewMessages()).thenReturn(List.of(message));
        User newCustomer = customer(20L, "cust2@example.com", "Cust2");
        when(userService.findOrCreateCustomer(eq("cust2@example.com"), any())).thenReturn(newCustomer);
        Ticket createdTicket = ticket(300L);
        when(ticketService.createTicketFromEmail(eq(newCustomer), anyString(), anyString(), anyString(), anyString(), isNull(), isNull(), isNull()))
                .thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(300L)).thenReturn(createdTicket);
        when(ticketAttachmentService.attachFromBytes(eq(300L), eq("invoice.pdf"), eq("application/pdf"), any(byte[].class), isNull()))
                .thenThrow(new StorageException("Attachment storage is not configured."));

        EmailPollResult result = service.processNewEmails();

        assertThat(result.processed()).isEqualTo(1);
        verify(inboundEmailService).markProcessed(message);
    }

    @Test
    void processNewEmails_providerFetchThrows_returnsZero_doesNotPropagate() {
        when(inboundEmailService.fetchNewMessages()).thenThrow(new RuntimeException("Graph is down"));

        EmailPollResult result = service.processNewEmails();

        assertThat(result).isEqualTo(EmailPollResult.EMPTY);
        verifyNoInteractions(ticketService, ticketAttachmentService, processedInboundEmailRepository);
    }

    @Test
    void processNewEmails_unexpectedFailureMidProcessing_leavesMessageUnreadForRetry() {
        InboundEmailMessage message = fixture("graph-11", "msg-11", null, "Subj", "body",
                "cust3@example.com", null, List.of());
        when(inboundEmailService.fetchNewMessages()).thenReturn(List.of(message));
        when(processedInboundEmailRepository.existsByInternetMessageId("msg-11")).thenThrow(new RuntimeException("DB hiccup"));

        EmailPollResult result = service.processNewEmails();

        assertThat(result.processed()).isZero();
        assertThat(result.errors()).isEqualTo(1);
        verify(inboundEmailService, never()).markProcessed(any());
    }

    @Test
    void processNewEmails_allSucceed_advancesCheckpointToTheNewestMessageInTheBatch() {
        Instant t1 = Instant.parse("2026-08-28T16:35:00Z");
        Instant t2 = Instant.parse("2026-08-28T16:40:00Z");
        InboundEmailMessage first = fixtureAt("g-1", "m-1", t1, "a@example.com");
        InboundEmailMessage second = fixtureAt("g-2", "m-2", t2, "b@example.com");
        when(inboundEmailService.fetchNewMessages()).thenReturn(List.of(first, second));
        stubSuccessfulTicketCreation("a@example.com", 501L);
        stubSuccessfulTicketCreation("b@example.com", 502L);

        EmailPollResult result = service.processNewEmails();

        assertThat(result.processed()).isEqualTo(2);
        verify(inboundEmailService).advanceCheckpoint(t2);
    }

    @Test
    void processNewEmails_transientFailureInTheMiddle_advancesCheckpointOnlyPastMessagesBeforeIt() {
        Instant t1 = Instant.parse("2026-08-28T16:35:00Z");
        Instant t2 = Instant.parse("2026-08-28T16:40:00Z");
        Instant t3 = Instant.parse("2026-08-28T16:45:00Z");
        InboundEmailMessage first = fixtureAt("g-1", "m-1", t1, "a@example.com");
        InboundEmailMessage second = fixtureAt("g-2", "m-2", t2, "b@example.com");
        InboundEmailMessage third = fixtureAt("g-3", "m-3", t3, "c@example.com");
        when(inboundEmailService.fetchNewMessages()).thenReturn(List.of(first, second, third));
        stubSuccessfulTicketCreation("a@example.com", 601L);
        // The second message hits a transient failure (e.g. a DB hiccup) - it must be retried,
        // never silently skipped by the checkpoint advancing past it.
        when(processedInboundEmailRepository.existsByInternetMessageId("m-2")).thenThrow(new RuntimeException("DB hiccup"));
        stubSuccessfulTicketCreation("c@example.com", 603L);

        EmailPollResult result = service.processNewEmails();

        assertThat(result.processed()).isEqualTo(2);
        assertThat(result.errors()).isEqualTo(1);
        verify(inboundEmailService, never()).markProcessed(second);
        // Even though the third message succeeded, the checkpoint may only advance up to the
        // first message - advancing to t3 would mean the second message is never retried again.
        verify(inboundEmailService).advanceCheckpoint(t1);
    }

    @Test
    void processNewEmails_firstMessageFailsTransiently_neverAdvancesCheckpointAtAll() {
        Instant t1 = Instant.parse("2026-08-28T16:35:00Z");
        Instant t2 = Instant.parse("2026-08-28T16:40:00Z");
        InboundEmailMessage first = fixtureAt("g-1", "m-1", t1, "a@example.com");
        InboundEmailMessage second = fixtureAt("g-2", "m-2", t2, "b@example.com");
        when(inboundEmailService.fetchNewMessages()).thenReturn(List.of(first, second));
        when(processedInboundEmailRepository.existsByInternetMessageId("m-1")).thenThrow(new RuntimeException("DB hiccup"));
        stubSuccessfulTicketCreation("b@example.com", 701L);

        EmailPollResult result = service.processNewEmails();

        assertThat(result.processed()).isEqualTo(1);
        assertThat(result.errors()).isEqualTo(1);
        verify(inboundEmailService).advanceCheckpoint(null);
    }

    @Test
    void processNewEmails_malformedMessageCountsAsHandled_checkpointAdvancesPastIt() {
        Instant t1 = Instant.parse("2026-08-28T16:35:00Z");
        InboundEmailMessage malformed = fixtureAt("g-1", "m-1", t1, "");

        when(inboundEmailService.fetchNewMessages()).thenReturn(List.of(malformed));

        EmailPollResult result = service.processNewEmails();

        assertThat(result.processed()).isZero();
        assertThat(result.skipped()).isEqualTo(1);
        verify(inboundEmailService).markProcessed(malformed);
        verify(inboundEmailService).advanceCheckpoint(t1);
    }

    @Test
    void processNewEmails_emptyBatch_advancesCheckpointWithNull() {
        when(inboundEmailService.fetchNewMessages()).thenReturn(List.of());

        service.processNewEmails();

        verify(inboundEmailService).advanceCheckpoint(null);
    }

    @Test
    void blankSubjectAndBody_getPlaceholderText_ratherThanFailingValidation() {
        InboundEmailMessage message = fixture("graph-12", "msg-12", null, "", "", "blank@example.com", null, List.of());
        User newCustomer = customer(30L, "blank@example.com", "Blank");
        when(userService.findOrCreateCustomer(eq("blank@example.com"), any())).thenReturn(newCustomer);
        Ticket createdTicket = ticket(400L);
        when(ticketService.createTicketFromEmail(eq(newCustomer), eq("(no subject)"), eq("(no message body)"),
                eq("(no message body)"), eq("graph-12"), isNull(), isNull(), isNull())).thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(400L)).thenReturn(createdTicket);

        Ticket result = service.processMessage(message);

        assertThat(result).isSameAs(createdTicket);
    }

    @Test
    void highConfidenceCorrelation_linksReporterToExistingTicket_neverCreatesNewTicket() {
        InboundEmailMessage message = fixture("graph-20", "msg-20", null, "HTTP 500 on invoice upload",
                "Getting a 500 error uploading invoices", "reporter2@example.com", "Reporter Two", List.of());
        User reporter = customer(60L, "reporter2@example.com", "Reporter Two");
        when(userService.findOrCreateCustomer("reporter2@example.com", "Reporter Two")).thenReturn(reporter);

        CorrelationResult highConfidence = new CorrelationResult(CorrelationMatchType.SAME_BUSINESS_ISSUE, 0.9, 900L,
                List.of("Shared failure signal (500) with similarity 0.55"));
        when(ticketCorrelationService.correlate(eq("HTTP 500 on invoice upload"), anyString())).thenReturn(highConfidence);

        Ticket existingTicket = ticket(900L);
        when(ticketService.linkAdditionalReporter(eq(900L), eq(reporter), eq("Getting a 500 error uploading invoices"),
                eq("graph-20"), isNull(), eq("Reporter Two"))).thenReturn(existingTicket);
        when(ticketRepository.getReferenceById(900L)).thenReturn(existingTicket);

        Ticket result = service.processMessage(message);

        assertThat(result).isSameAs(existingTicket);
        verify(ticketService, never()).createTicketFromEmail(any(), any(), any(), any(), any(), any(), any(), any());
        verify(ticketCorrelationService).recordDecision("graph-20", highConfidence);
    }

    @Test
    void mediumConfidenceCorrelation_stillCreatesItsOwnTicket_flaggedAsPossibleDuplicate() {
        InboundEmailMessage message = fixture("graph-21", "msg-21", null, "Cannot log in to dashboard",
                "I am unable to log in to my dashboard account", "reporter3@example.com", "Reporter Three", List.of());
        User reporter = customer(61L, "reporter3@example.com", "Reporter Three");
        when(userService.findOrCreateCustomer("reporter3@example.com", "Reporter Three")).thenReturn(reporter);

        CorrelationResult mediumConfidence = new CorrelationResult(CorrelationMatchType.POSSIBLE_DUPLICATE, 0.6, 910L,
                List.of("Moderate subject/body similarity (0.60)"));
        when(ticketCorrelationService.correlate(eq("Cannot log in to dashboard"), anyString())).thenReturn(mediumConfidence);

        Ticket createdTicket = ticket(920L);
        when(ticketService.createTicketFromEmail(eq(reporter), eq("Cannot log in to dashboard"), anyString(), anyString(),
                eq("graph-21"), isNull(), eq(910L), eq("Reporter Three"))).thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(920L)).thenReturn(createdTicket);

        Ticket result = service.processMessage(message);

        assertThat(result).isSameAs(createdTicket);
        verify(ticketService, never()).linkAdditionalReporter(any(), any(), any(), any(), any(), any());
        verify(ticketService).createTicketFromEmail(eq(reporter), eq("Cannot log in to dashboard"), anyString(), anyString(),
                eq("graph-21"), isNull(), eq(910L), eq("Reporter Three"));
        verify(ticketCorrelationService).recordDecision("graph-21", mediumConfidence);
    }

    @Test
    void linkedInGenericSender_personA_capturesTheirOwnDisplayName_notTheSharedUsersStaleName() {
        // The reported bug's mechanism: `sharedLinkedInUser` is the ONE User row every LinkedIn
        // notification resolves to (its own stored name belongs to whichever sender created it
        // first) - the fix must still capture THIS message's real sender from its own header.
        User sharedLinkedInUser = customer(70L, "messaging-digest-noreply@linkedin.com", "Narmadha . via LinkedIn");
        when(userService.findOrCreateCustomer("messaging-digest-noreply@linkedin.com", "Karthik Kumar via LinkedIn"))
                .thenReturn(sharedLinkedInUser);
        InboundEmailMessage message = fixture("li-1", "li-msg-1", null, "You have 1 new message",
                "Karthik Kumar\n\nView message: ...", "messaging-digest-noreply@linkedin.com",
                "Karthik Kumar via LinkedIn", List.of());
        Ticket createdTicket = ticket(950L);
        when(ticketService.createTicketFromEmail(eq(sharedLinkedInUser), anyString(), anyString(), anyString(),
                eq("li-1"), isNull(), isNull(), eq("Karthik Kumar via LinkedIn"))).thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(950L)).thenReturn(createdTicket);

        service.processMessage(message);

        verify(ticketService).createTicketFromEmail(eq(sharedLinkedInUser), anyString(), anyString(), anyString(),
                eq("li-1"), isNull(), isNull(), eq("Karthik Kumar via LinkedIn"));
    }

    @Test
    void linkedInGenericSender_personB_replyOnSameThread_capturesPersonBNotPersonA() {
        // LinkedIn digests commonly land in one Gmail thread regardless of which member they're
        // about, so this is Scenario A (same conversationId, always attaches) - the exact path
        // that produced TKT-000113's mixed-up display in the reported bug.
        User sharedLinkedInUser = customer(70L, "messaging-digest-noreply@linkedin.com", "Narmadha . via LinkedIn");
        Ticket existingTicket = ticket(951L);
        existingTicket.setCustomer(sharedLinkedInUser);
        when(ticketRepository.findByGraphConversationId("li-thread-1")).thenReturn(Optional.of(existingTicket));
        when(userService.findOrCreateCustomer("messaging-digest-noreply@linkedin.com", "Karthik Kumar via LinkedIn"))
                .thenReturn(sharedLinkedInUser);
        when(ticketRepository.getReferenceById(951L)).thenReturn(existingTicket);

        InboundEmailMessage message = fixture("li-2", "li-msg-2", "li-thread-1", "You have 1 new message",
                "Karthik Kumar\n\nView message: ...", "messaging-digest-noreply@linkedin.com",
                "Karthik Kumar via LinkedIn", List.of());

        service.processMessage(message);

        verify(ticketService).recordInboundEmailMessage(951L, sharedLinkedInUser,
                "Karthik Kumar\n\nView message: ...", "li-2", "li-thread-1", "Karthik Kumar via LinkedIn");
    }

    @Test
    void linkedInGenericSender_missingDisplayName_fallsBackGracefully_neverInventsOrReusesAnotherName() {
        User sharedLinkedInUser = customer(70L, "messaging-digest-noreply@linkedin.com", "Narmadha . via LinkedIn");
        when(userService.findOrCreateCustomer("messaging-digest-noreply@linkedin.com", null)).thenReturn(sharedLinkedInUser);
        InboundEmailMessage message = fixture("li-3", "li-msg-3", null, "You have 1 new message",
                "body", "messaging-digest-noreply@linkedin.com", null, List.of());
        Ticket createdTicket = ticket(952L);
        when(ticketService.createTicketFromEmail(eq(sharedLinkedInUser), anyString(), anyString(), anyString(),
                eq("li-3"), isNull(), isNull(), eq("Unknown reporter via LinkedIn"))).thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(952L)).thenReturn(createdTicket);

        service.processMessage(message);

        verify(ticketService).createTicketFromEmail(eq(sharedLinkedInUser), anyString(), anyString(), anyString(),
                eq("li-3"), isNull(), isNull(), eq("Unknown reporter via LinkedIn"));
    }

    @Test
    void normalSender_missingDisplayName_neverGetsAGenericFallbackLabel() {
        // The fallback text is reserved for known shared/generic addresses - a normal sender with
        // no display name must keep behaving exactly as before (null, not a fabricated label).
        InboundEmailMessage message = fixture("graph-30", "msg-30", null, "Subj", "body",
                "plain@example.com", null, List.of());
        User newCustomer = customer(15L, "plain@example.com", "Plain");
        when(userService.findOrCreateCustomer(eq("plain@example.com"), any())).thenReturn(newCustomer);
        Ticket createdTicket = ticket(960L);
        when(ticketService.createTicketFromEmail(eq(newCustomer), anyString(), anyString(), anyString(), anyString(),
                isNull(), isNull(), isNull())).thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(960L)).thenReturn(createdTicket);

        service.processMessage(message);

        verify(ticketService).createTicketFromEmail(eq(newCustomer), anyString(), anyString(), anyString(), anyString(),
                isNull(), isNull(), isNull());
    }

    private void stubSuccessfulTicketCreation(String email, long ticketId) {
        User customer = customer(ticketId, email, email);
        when(userService.findOrCreateCustomer(eq(email), any())).thenReturn(customer);
        Ticket createdTicket = ticket(ticketId);
        // fixtureAt() passes fromEmail as fromName too, so the resolved senderDisplayName equals
        // the email address itself here - not null.
        when(ticketService.createTicketFromEmail(eq(customer), anyString(), anyString(), anyString(), anyString(), isNull(), isNull(), eq(email)))
                .thenReturn(createdTicket);
        when(ticketRepository.getReferenceById(ticketId)).thenReturn(createdTicket);
    }

    private InboundEmailMessage fixtureAt(String providerMessageId, String internetMessageId, Instant receivedAt, String fromEmail) {
        return new InboundEmailMessage(providerMessageId, internetMessageId, null, fromEmail, fromEmail,
                "Subj", "body", receivedAt, List.of());
    }

    private InboundEmailMessage fixture(String providerMessageId, String internetMessageId, String conversationId,
                                         String subject, String body, String fromEmail, String fromName,
                                         List<InboundAttachment> attachments) {
        return new InboundEmailMessage(providerMessageId, internetMessageId, conversationId, fromEmail, fromName,
                subject, body, Instant.now(), attachments);
    }

    private Ticket ticket(Long id) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        return ticket;
    }

    private User customer(Long id, String email, String name) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setName(name);
        user.setRole(Role.CUSTOMER);
        return user;
    }
}
