package com.helpdesk.support.service;

import com.helpdesk.support.dto.request.AssignTicketRequest;
import com.helpdesk.support.dto.request.CreateTicketRequest;
import com.helpdesk.support.dto.request.UpdateTicketRequest;
import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.TicketComment;
import com.helpdesk.support.entity.TicketHistory;
import com.helpdesk.support.entity.TicketReporter;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.MessageDirection;
import com.helpdesk.support.entity.enums.MessageType;
import com.helpdesk.support.entity.enums.NotificationType;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.entity.enums.TicketPriority;
import com.helpdesk.support.entity.enums.TicketStatus;
import com.helpdesk.support.repository.EmailLogRepository;
import com.helpdesk.support.repository.TicketCommentRepository;
import com.helpdesk.support.repository.TicketHistoryRepository;
import com.helpdesk.support.repository.TicketReporterRepository;
import com.helpdesk.support.repository.TicketRepository;
import com.helpdesk.support.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Assignment-email behavior specifically - see the class javadoc on {@code TicketService} for
 * the full assignment flow. These tests mock {@link ApplicationEventPublisher} directly (rather
 * than exercising {@link TicketNotificationEventListener}/{@link TicketNotificationService}),
 * which is deliberate: TicketService's own responsibility ends at "publish the right event with
 * the right recipient, or don't publish one at all" - what happens to that event afterward
 * (AFTER_COMMIT delivery, actually calling EmailService, recording email_log) is a different
 * class's job and is tested there (see TicketNotificationServiceTest).
 */
@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    private final TicketRepository ticketRepository = mock(TicketRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService userService = mock(UserService.class);
    private final TicketHistoryRepository ticketHistoryRepository = mock(TicketHistoryRepository.class);
    private final TicketCommentRepository ticketCommentRepository = mock(TicketCommentRepository.class);
    private final EmailLogRepository emailLogRepository = mock(EmailLogRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final AssignmentService assignmentService = mock(AssignmentService.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final NotificationSettingsService notificationSettingsService = mock(NotificationSettingsService.class);
    private final TicketReporterRepository ticketReporterRepository = mock(TicketReporterRepository.class);

    private final TicketService service = new TicketService(ticketRepository, userRepository, userService,
            ticketHistoryRepository, ticketCommentRepository, emailLogRepository, eventPublisher,
            assignmentService, notificationService, notificationSettingsService, ticketReporterRepository);

    /** All notification toggles default enabled - see NotificationSettingsSeeder for why. */
    @BeforeEach
    void setUpNotificationSettings() {
        lenient().when(notificationSettingsService.isAgentAssignmentNotificationEnabled()).thenReturn(true);
        lenient().when(notificationSettingsService.isCustomerTicketCreatedNotificationEnabled()).thenReturn(true);
        lenient().when(notificationSettingsService.isCustomerAgentReplyNotificationEnabled()).thenReturn(true);
        lenient().when(notificationSettingsService.isCustomerResolvedNotificationEnabled()).thenReturn(true);
        lenient().when(notificationSettingsService.isCustomerClosedNotificationEnabled()).thenReturn(true);
    }

    @Test
    void assignTicket_manualAssignment_publishesAssignmentEmailAndInAppNotification() {
        Ticket ticket = ticket(10L, "TKT-000010", TicketStatus.OPEN, null);
        User agent = agent(5L, "agent@example.com", true);
        when(ticketRepository.findById(10L)).thenReturn(Optional.of(ticket));
        when(userRepository.findById(5L)).thenReturn(Optional.of(agent));
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        service.assignTicket(10L, new AssignTicketRequest(5L, null));

        ArgumentCaptor<TicketNotificationEvent> captor = ArgumentCaptor.forClass(TicketNotificationEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().recipientEmail()).isEqualTo("agent@example.com");
        assertThat(captor.getValue().content().subject()).contains("assigned to you");
        verify(notificationService).notifyAgent(eq(agent), any(), eq(NotificationType.ASSIGNED), any(), any());
    }

    @Test
    void roundRobinAssignment_publishesAssignmentEmailToTheAutomaticallySelectedAgent() {
        Ticket ticket = ticket(11L, "TKT-000011", TicketStatus.OPEN, null);
        User agent = agent(6L, "roundrobin-agent@example.com", true);
        when(ticketRepository.findById(11L)).thenReturn(Optional.of(ticket));
        when(assignmentService.resolveAutoAssignee()).thenReturn(agent);
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        service.applyAutoAssignmentAfterCommit(11L);

        ArgumentCaptor<TicketNotificationEvent> captor = ArgumentCaptor.forClass(TicketNotificationEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().recipientEmail()).isEqualTo("roundrobin-agent@example.com");
        verify(notificationService).notifyAgent(eq(agent), any(), eq(NotificationType.AUTO_ASSIGNED), any(), any());
    }

    @Test
    void reassignmentToADifferentAgent_notifiesOnlyTheNewAgent() {
        User oldAgent = agent(1L, "old-agent@example.com", true);
        User newAgent = agent(2L, "new-agent@example.com", true);
        Ticket ticket = ticket(12L, "TKT-000012", TicketStatus.ASSIGNED, oldAgent);
        when(ticketRepository.findById(12L)).thenReturn(Optional.of(ticket));
        when(userRepository.findById(2L)).thenReturn(Optional.of(newAgent));
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        service.updateTicket(12L, updateRequest(TicketStatus.ASSIGNED, 2L), null);

        ArgumentCaptor<TicketNotificationEvent> captor = ArgumentCaptor.forClass(TicketNotificationEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().recipientEmail()).isEqualTo("new-agent@example.com");
    }

    @Test
    void assigningToAnInactiveAgent_skipsTheEmail_butStillAssignsAndRecordsHistory() {
        Ticket ticket = ticket(13L, "TKT-000013", TicketStatus.OPEN, null);
        User inactiveAgent = agent(7L, "inactive-agent@example.com", false);
        when(ticketRepository.findById(13L)).thenReturn(Optional.of(ticket));
        when(userRepository.findById(7L)).thenReturn(Optional.of(inactiveAgent));
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = service.assignTicket(13L, new AssignTicketRequest(7L, null));

        assertThat(response.assignedAgent().id()).isEqualTo(7L);
        verify(eventPublisher, never()).publishEvent(any(TicketNotificationEvent.class));
        // The in-app notification and history are unaffected by the active check - only the
        // email is gated.
        verify(notificationService).notifyAgent(eq(inactiveAgent), any(), eq(NotificationType.ASSIGNED), any(), any());
        verify(ticketHistoryRepository, atLeastOnce()).save(any());
    }

    @Test
    void assigningToAnAgentWithNoEmailOnFile_skipsTheEmailWithoutThrowing() {
        Ticket ticket = ticket(14L, "TKT-000014", TicketStatus.OPEN, null);
        User agentWithoutEmail = agent(8L, null, true);
        when(ticketRepository.findById(14L)).thenReturn(Optional.of(ticket));
        when(userRepository.findById(8L)).thenReturn(Optional.of(agentWithoutEmail));
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        service.assignTicket(14L, new AssignTicketRequest(8L, null));

        verify(eventPublisher, never()).publishEvent(any(TicketNotificationEvent.class));
    }

    @Test
    void reassigningToTheSameAgentAgain_doesNotSendADuplicateEmail() {
        User agent = agent(3L, "agent@example.com", true);
        Ticket ticket = ticket(15L, "TKT-000015", TicketStatus.ASSIGNED, agent);
        when(ticketRepository.findById(15L)).thenReturn(Optional.of(ticket));
        when(userRepository.findById(3L)).thenReturn(Optional.of(agent));
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        service.assignTicket(15L, new AssignTicketRequest(3L, null));

        verify(eventPublisher, never()).publishEvent(any(TicketNotificationEvent.class));
        verify(notificationService, never()).notifyAgent(any(), any(), any(), any(), any());
    }

    /**
     * The customer "we've received your request" confirmation email is permanently disabled at
     * the code level (the send call was removed from createTicket entirely - see TicketService),
     * not gated by a setting - so this asserts it unconditionally, with no toggle to stub.
     * createTicket still publishes a TicketAutoAssignmentEvent, so this filters to
     * TicketNotificationEvent specifically rather than asserting publishEvent is never called at
     * all. Since TicketNotificationService (and therefore every EmailLog row) is only ever
     * reached via a published TicketNotificationEvent, this is equivalent to asserting no
     * EmailLog row is ever written for this email - there is no other path that could create one.
     */
    @Test
    void createTicket_neverSendsCustomerTicketCreatedConfirmationEmail() {
        User customer = agent(90L, "web-customer@example.com", true);
        when(userService.findOrCreateCustomer("web-customer@example.com", "Web Customer")).thenReturn(customer);
        stubTicketPersistence();

        var response = service.createTicket(webRequest(), null);

        assertThat(response.id()).isNotNull();
        assertThat(response.customer().email()).isEqualTo("web-customer@example.com");
        verify(eventPublisher, never()).publishEvent(any(TicketNotificationEvent.class));
    }

    @Test
    void createTicketFromEmail_neverSendsCustomerTicketCreatedConfirmationEmail() {
        User customer = agent(93L, "email-customer@example.com", true);
        stubTicketPersistence();

        Ticket result = service.createTicketFromEmail(customer, "Subject", "Summary", "Raw body", "graph-2", "conv-2", null);

        assertThat(result.getId()).isNotNull();
        assertThat(result.getCustomer().getEmail()).isEqualTo("email-customer@example.com");
        // The admin new-ticket alert must still fire - only the customer-facing confirmation is
        // gone, so this checks specifically that no event carries the customer's own address.
        verify(eventPublisher, never()).publishEvent(argThat((Object event) ->
                event instanceof TicketNotificationEvent tne && "email-customer@example.com".equals(tne.recipientEmail())));
        verify(notificationService).notifyAdmins(any(), anyString(), anyString());
    }

    private void stubTicketPersistence() {
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            t.setId(999L);
            return t;
        });
        when(ticketRepository.saveAndFlush(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateTicketRequest webRequest() {
        return new CreateTicketRequest("Subject", "Description", "web-customer@example.com", "Web Customer",
                null, null, TicketPriority.MEDIUM);
    }

    @Test
    void createTicketFromEmail_preservesRawBodyAsInitialInboundEmailComment_descriptionIsTheSummary() {
        User customer = agent(80L, "customer2@example.com", true);
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            t.setId(500L);
            return t;
        });
        when(ticketRepository.saveAndFlush(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

        Ticket result = service.createTicketFromEmail(customer, "Subject", "Summary text", "Raw original body",
                "graph-200", "conv-200", null);

        assertThat(result.getDescription()).isEqualTo("Summary text");
        ArgumentCaptor<TicketComment> commentCaptor = ArgumentCaptor.forClass(TicketComment.class);
        verify(ticketCommentRepository).save(commentCaptor.capture());
        assertThat(commentCaptor.getValue().getContent()).isEqualTo("Raw original body");
        assertThat(commentCaptor.getValue().getAuthor()).isSameAs(customer);
        assertThat(commentCaptor.getValue().getDirection()).isEqualTo(MessageDirection.INBOUND);
        assertThat(commentCaptor.getValue().getMessageType()).isEqualTo(MessageType.EMAIL);
        assertThat(commentCaptor.getValue().getProviderMessageId()).isEqualTo("graph-200");
    }

    @Test
    void linkAdditionalReporter_newReporter_recordsReporterHistoryCommentAndSendsAcknowledgement() {
        Ticket existingTicket = ticket(50L, "TKT-000050", TicketStatus.OPEN, null);
        User reporter = agent(70L, "reporter@example.com", true);
        when(ticketRepository.findById(50L)).thenReturn(Optional.of(existingTicket));
        when(ticketReporterRepository.existsByTicketIdAndReporterId(50L, 70L)).thenReturn(false);
        when(notificationSettingsService.isReporterLinkedNotificationEnabled()).thenReturn(true);

        Ticket result = service.linkAdditionalReporter(50L, reporter, "Raw body content", "graph-99", "conv-99");

        assertThat(result).isSameAs(existingTicket);

        ArgumentCaptor<TicketReporter> reporterCaptor = ArgumentCaptor.forClass(TicketReporter.class);
        verify(ticketReporterRepository).save(reporterCaptor.capture());
        assertThat(reporterCaptor.getValue().getReporter()).isSameAs(reporter);
        assertThat(reporterCaptor.getValue().getTicket()).isSameAs(existingTicket);

        ArgumentCaptor<TicketComment> commentCaptor = ArgumentCaptor.forClass(TicketComment.class);
        verify(ticketCommentRepository).save(commentCaptor.capture());
        assertThat(commentCaptor.getValue().getContent()).isEqualTo("Raw body content");
        assertThat(commentCaptor.getValue().getAuthor()).isSameAs(reporter);

        ArgumentCaptor<TicketHistory> historyCaptor = ArgumentCaptor.forClass(TicketHistory.class);
        verify(ticketHistoryRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getFieldChanged()).isEqualTo("relatedReport");
        assertThat(historyCaptor.getValue().getNewValue()).contains("reporter@example.com");

        ArgumentCaptor<TicketNotificationEvent> eventCaptor = ArgumentCaptor.forClass(TicketNotificationEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().recipientEmail()).isEqualTo("reporter@example.com");
    }

    @Test
    void linkAdditionalReporter_alreadyLinkedReporter_doesNotDuplicateRowOrResendAcknowledgement() {
        Ticket existingTicket = ticket(51L, "TKT-000051", TicketStatus.OPEN, null);
        User reporter = agent(71L, "reporter2@example.com", true);
        when(ticketRepository.findById(51L)).thenReturn(Optional.of(existingTicket));
        when(ticketReporterRepository.existsByTicketIdAndReporterId(51L, 71L)).thenReturn(true);

        service.linkAdditionalReporter(51L, reporter, "Second raw body", "graph-100", null);

        verify(ticketReporterRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(TicketNotificationEvent.class));
        // The message itself is still preserved on the conversation even for an already-known reporter.
        verify(ticketCommentRepository).save(any(TicketComment.class));
    }

    @Test
    void linkAdditionalReporter_primaryRequesterReportingAgain_doesNotCreateReporterRowOrEmail() {
        Ticket existingTicket = ticket(52L, "TKT-000052", TicketStatus.OPEN, null);
        User primaryCustomer = existingTicket.getCustomer();
        when(ticketRepository.findById(52L)).thenReturn(Optional.of(existingTicket));

        service.linkAdditionalReporter(52L, primaryCustomer, "Another email from the same customer", "graph-101", null);

        verify(ticketReporterRepository, never()).existsByTicketIdAndReporterId(any(), any());
        verify(ticketReporterRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(TicketNotificationEvent.class));
    }

    private Ticket ticket(Long id, String ticketNumber, TicketStatus status, User assignedAgent) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        ticket.setTicketNumber(ticketNumber);
        ticket.setSubject("Subject " + id);
        ticket.setDescription("Description " + id);
        ticket.setStatus(status);
        ticket.setPriority(TicketPriority.MEDIUM);
        ticket.setCustomer(agent(999L, "customer@example.com", true));
        ticket.setAssignedAgent(assignedAgent);
        return ticket;
    }

    private User agent(Long id, String email, boolean active) {
        User user = new User();
        user.setId(id);
        user.setName("Agent " + id);
        user.setEmail(email);
        user.setRole(Role.SUPPORT_AGENT);
        user.setActive(active);
        return user;
    }

    private UpdateTicketRequest updateRequest(TicketStatus status, Long assignedAgentId) {
        return new UpdateTicketRequest("Subject", "Description", null, TicketPriority.MEDIUM, status, assignedAgentId);
    }
}
