package com.helpdesk.support.service;

import com.helpdesk.support.dto.request.AssignTicketRequest;
import com.helpdesk.support.dto.request.CreateCommentRequest;
import com.helpdesk.support.dto.request.CreateTicketRequest;
import com.helpdesk.support.dto.request.UpdatePriorityRequest;
import com.helpdesk.support.dto.request.UpdateReadStatusRequest;
import com.helpdesk.support.dto.request.UpdateStatusRequest;
import com.helpdesk.support.dto.request.UpdateTicketRequest;
import com.helpdesk.support.dto.response.CommentResponse;
import com.helpdesk.support.dto.response.EmailLogResponse;
import com.helpdesk.support.dto.response.ReporterSummaryResponse;
import com.helpdesk.support.dto.response.TicketHistoryResponse;
import com.helpdesk.support.dto.response.TicketResponse;
import com.helpdesk.support.dto.response.UserSummaryResponse;
import com.helpdesk.support.email.EmailTemplates;
import com.helpdesk.support.entity.EmailLog;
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
import com.helpdesk.support.entity.enums.TicketSource;
import com.helpdesk.support.entity.enums.TicketStatus;
import com.helpdesk.support.exception.InvalidRequestException;
import com.helpdesk.support.exception.ResourceNotFoundException;
import com.helpdesk.support.repository.EmailLogRepository;
import com.helpdesk.support.repository.NotificationRepository;
import com.helpdesk.support.repository.ProcessedInboundEmailRepository;
import com.helpdesk.support.repository.TicketAttachmentRepository;
import com.helpdesk.support.repository.TicketCommentRepository;
import com.helpdesk.support.repository.TicketCorrelationLogRepository;
import com.helpdesk.support.repository.TicketHistoryRepository;
import com.helpdesk.support.repository.TicketReporterRepository;
import com.helpdesk.support.repository.TicketRepository;
import com.helpdesk.support.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final TicketHistoryRepository ticketHistoryRepository;
    private final TicketCommentRepository ticketCommentRepository;
    private final EmailLogRepository emailLogRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AssignmentService assignmentService;
    private final NotificationService notificationService;
    private final NotificationSettingsService notificationSettingsService;
    private final TicketReporterRepository ticketReporterRepository;
    private final TicketAttachmentRepository ticketAttachmentRepository;
    private final ProcessedInboundEmailRepository processedInboundEmailRepository;
    private final NotificationRepository notificationRepository;
    private final TicketCorrelationLogRepository ticketCorrelationLogRepository;

    public TicketService(TicketRepository ticketRepository,
                          UserRepository userRepository,
                          UserService userService,
                          TicketHistoryRepository ticketHistoryRepository,
                          TicketCommentRepository ticketCommentRepository,
                          EmailLogRepository emailLogRepository,
                          ApplicationEventPublisher eventPublisher,
                          AssignmentService assignmentService,
                          NotificationService notificationService,
                          NotificationSettingsService notificationSettingsService,
                          TicketReporterRepository ticketReporterRepository,
                          TicketAttachmentRepository ticketAttachmentRepository,
                          ProcessedInboundEmailRepository processedInboundEmailRepository,
                          NotificationRepository notificationRepository,
                          TicketCorrelationLogRepository ticketCorrelationLogRepository) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.ticketHistoryRepository = ticketHistoryRepository;
        this.ticketCommentRepository = ticketCommentRepository;
        this.emailLogRepository = emailLogRepository;
        this.eventPublisher = eventPublisher;
        this.assignmentService = assignmentService;
        this.notificationService = notificationService;
        this.notificationSettingsService = notificationSettingsService;
        this.ticketReporterRepository = ticketReporterRepository;
        this.ticketAttachmentRepository = ticketAttachmentRepository;
        this.processedInboundEmailRepository = processedInboundEmailRepository;
        this.notificationRepository = notificationRepository;
        this.ticketCorrelationLogRepository = ticketCorrelationLogRepository;
    }

    /**
     * Creates a ticket from the web Create Ticket form. Deliberately does NOT send the customer a
     * "we've received your request" confirmation email - that send was removed by product
     * decision (not gated behind a setting; {@link EmailTemplates#ticketCreated} is kept for
     * reference/tests but no longer called from either creation path - see
     * {@link #createTicketFromEmail} for the other one). Auto-assignment and every other
     * notification (agent assignment, admin new-ticket alert, public reply, resolved, closed)
     * are unaffected.
     */
    public TicketResponse createTicket(CreateTicketRequest request, Long createdByUserId) {
        User customer = userService.findOrCreateCustomer(request.requesterEmail(), request.requesterName());

        User assignedAgent = null;
        if (request.assignedAgentId() != null) {
            assignedAgent = userRepository.findById(request.assignedAgentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Agent not found with id " + request.assignedAgentId()));
        }

        Ticket ticket = new Ticket();
        ticket.setSubject(request.subject());
        ticket.setDescription(request.description());
        ticket.setCustomer(customer);
        ticket.setAssignedAgent(assignedAgent);
        ticket.setCategory(request.category());
        ticket.setPriority(request.priority());
        ticket.setStatus(assignedAgent != null ? TicketStatus.ASSIGNED : TicketStatus.OPEN);
        ticket.setSource(TicketSource.WEB);

        Ticket saved = persistNewTicket(ticket, resolveChangedBy(createdByUserId));
        eventPublisher.publishEvent(new TicketAutoAssignmentEvent(saved.getId()));

        return toResponse(saved);
    }

    /**
     * Creates a ticket on behalf of an inbound support email rather than the Create Ticket
     * form. Bypasses {@link CreateTicketRequest}'s validation (inbound content is untrusted,
     * not a trusted frontend submission) but otherwise persists exactly like {@link #createTicket} -
     * including that neither path sends the customer a "we've received your request"
     * confirmation email (see {@link #createTicket}'s javadoc for why).
     * Returns the entity (not a DTO) since EmailToTicketService needs it to link the
     * ProcessedInboundEmail row and attach files.
     *
     * <p>{@code description} is the (possibly summarized) text that becomes the ticket's visible
     * description; {@code rawBody} is the original, untouched email body, which is preserved
     * verbatim as the ticket's first conversation entry (see {@link #recordInboundEmailComment})
     * exactly like a reply would be - so the original is never destroyed even when
     * {@code description} has been shortened by {@code EmailSummaryService}.
     * {@code possibleDuplicateOfTicketId} is set by the caller when
     * {@code TicketCorrelationService} found only a MEDIUM-confidence match - non-null purely as
     * an admin-review hint, never auto-merged.
     */
    public Ticket createTicketFromEmail(User customer, String subject, String description, String rawBody,
                                         String providerMessageId, String graphConversationId,
                                         Long possibleDuplicateOfTicketId) {
        return createTicketFromEmail(customer, subject, description, rawBody, providerMessageId,
                graphConversationId, possibleDuplicateOfTicketId, null);
    }

    /**
     * Same as the overload above, plus {@code senderDisplayName} - the literal sender name
     * extracted from this specific inbound email, preserved on the opening comment independently
     * of {@code customer} (see {@link TicketComment#getSenderDisplayName()} for why: a generic/
     * shared sender address like LinkedIn's notification mailbox resolves every different real
     * person to the same {@code customer} row, so the per-message display name is the only place
     * their actual identity survives). Null behaves exactly like the overload above.
     */
    public Ticket createTicketFromEmail(User customer, String subject, String description, String rawBody,
                                         String providerMessageId, String graphConversationId,
                                         Long possibleDuplicateOfTicketId, String senderDisplayName) {
        Ticket ticket = new Ticket();
        ticket.setSubject(subject);
        ticket.setDescription(description);
        ticket.setCustomer(customer);
        ticket.setAssignedAgent(null);
        ticket.setCategory(null);
        ticket.setPriority(TicketPriority.MEDIUM);
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setSource(TicketSource.EMAIL);
        ticket.setGraphConversationId(graphConversationId);
        ticket.setPossibleDuplicateOfTicketId(possibleDuplicateOfTicketId);

        Ticket saved = persistNewTicket(ticket, null);
        recordInboundEmailComment(saved, customer, rawBody, providerMessageId, graphConversationId, senderDisplayName);
        eventPublisher.publishEvent(new TicketAutoAssignmentEvent(saved.getId()));

        // Admin/manager alert - only for automatically (email) created tickets. A human agent
        // creating a ticket via the web form doesn't need to be told they just did that.
        List<User> admins = notificationService.notifyAdmins(saved, "New ticket created",
                "%s from %s - %s".formatted(saved.getTicketNumber(), saved.getCustomer().getEmail(), saved.getSubject()));
        for (User admin : admins) {
            eventPublisher.publishEvent(new TicketNotificationEvent(saved.getId(), admin.getEmail(), EmailTemplates.newTicketAdminAlert(saved)));
        }

        return saved;
    }

    /**
     * Attaches a NEW report (a different Gmail thread, from any sender) to an EXISTING ticket
     * that {@code TicketCorrelationService} determined - with HIGH confidence - describes the
     * same underlying issue. Never overwrites the ticket's original primary requester
     * ({@link Ticket#getCustomer()}): if {@code reporter} isn't already the primary requester or
     * a previously-linked reporter, they're recorded as an additional {@link TicketReporter}
     * (idempotent - linking the same person twice is a no-op) and a system history entry records
     * the correlation for the agent working the ticket. The reporter's raw email is preserved on
     * the conversation exactly like any other inbound message. The reporter receives an
     * acknowledgement email naming ONLY this ticket's number/subject - never the primary
     * requester's identity or any other reporter's details (see
     * {@link EmailTemplates#reportLinkedToExistingTicket}).
     */
    public Ticket linkAdditionalReporter(Long ticketId, User reporter, String rawBody,
                                          String providerMessageId, String providerConversationId) {
        return linkAdditionalReporter(ticketId, reporter, rawBody, providerMessageId, providerConversationId, null);
    }

    /**
     * Same as the overload above, plus {@code senderDisplayName} - see
     * {@link #createTicketFromEmail(User, String, String, String, String, String, Long, String)}'s
     * javadoc for why this exists. Particularly important here: two different real people sharing
     * one generic sender address (and therefore one {@code reporter} User row) must still each
     * show their own name on their own message - never the other's, and never whichever of them
     * happened to be linked first.
     */
    public Ticket linkAdditionalReporter(Long ticketId, User reporter, String rawBody,
                                          String providerMessageId, String providerConversationId,
                                          String senderDisplayName) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + ticketId));

        boolean isPrimaryRequester = ticket.getCustomer().getId().equals(reporter.getId());
        boolean isNewReporter = !isPrimaryRequester
                && !ticketReporterRepository.existsByTicketIdAndReporterId(ticketId, reporter.getId());
        if (isNewReporter) {
            TicketReporter ticketReporter = new TicketReporter();
            ticketReporter.setTicket(ticket);
            ticketReporter.setReporter(reporter);
            ticketReporterRepository.save(ticketReporter);
            recordHistory(ticket, "relatedReport", null, "Related issue reported by " + reporter.getEmail(), reporter);
        }

        recordInboundEmailComment(ticket, reporter, rawBody, providerMessageId, providerConversationId, senderDisplayName);

        // A linked report is meaningful new activity on this ticket even though none of its own
        // fields changed - touch() + save so it sorts to the top of updatedAt-ordered ticket lists.
        // Also marks it unread: this is new customer-side activity nobody has triaged yet.
        ticket.touch();
        ticket.setRead(false);
        ticketRepository.save(ticket);

        if (isNewReporter && notificationSettingsService.isReporterLinkedNotificationEnabled()) {
            eventPublisher.publishEvent(new TicketNotificationEvent(ticket.getId(), reporter.getEmail(),
                    EmailTemplates.reportLinkedToExistingTicket(ticket)));
        }

        return ticket;
    }

    /**
     * Handles {@link TicketAutoAssignmentEvent}, published by both ticket-creation paths above.
     * REQUIRES_NEW + AFTER_COMMIT for exactly the reason {@code TicketNotificationService} is:
     * this is only ever invoked (via {@link TicketAutoAssignmentEventListener}) after the
     * ticket's own creating transaction has already committed. Resolving assignment
     * *synchronously inside* that creating transaction would mean a failure here - even one
     * caught locally - marks the shared transaction rollback-only the moment any nested
     * repository call throws (Spring's AOP advice does this at the call boundary, before a local
     * catch ever runs), so the ticket's own commit would fail with UnexpectedRollbackException
     * over nothing more than an auto-assignment hiccup. Running in a fresh, already-after-commit
     * transaction means the worst case is simply a ticket that stays unassigned, exactly like
     * MANUAL mode - never a lost ticket. (Same class of propagation pitfall as the Phase 6/7
     * notification and attachment paths - see TicketNotificationService's javadoc.)
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void applyAutoAssignmentAfterCommit(Long ticketId) {
        try {
            Ticket ticket = ticketRepository.findById(ticketId).orElse(null);
            if (ticket == null || ticket.getAssignedAgent() != null) {
                return;
            }
            User agent = assignmentService.resolveAutoAssignee();
            if (agent == null) {
                return;
            }

            ticket.setAssignedAgent(agent);
            if (ticket.getStatus() == TicketStatus.OPEN) {
                ticket.setStatus(TicketStatus.ASSIGNED);
            }
            Ticket saved = ticketRepository.saveAndFlush(ticket);
            recordHistory(saved, "autoAssignedAgent", null, String.valueOf(agent.getId()), null);

            notifyAssignedAgent(saved, agent);
            notificationService.notifyAgent(agent, saved, NotificationType.AUTO_ASSIGNED,
                    "Ticket auto-assigned to you", "%s - %s".formatted(saved.getTicketNumber(), saved.getSubject()));
        } catch (Exception e) {
            log.error("Auto-assignment failed for ticket {} - it remains unassigned", ticketId, e);
        }
    }

    /**
     * Publishes the "assigned to you" email event for {@code agent} - unless they're inactive or
     * have no email on file, in which case the email is skipped (an inactive agent shouldn't be
     * emailed about work) but the assignment itself, its history entry, and the in-app
     * notification are unaffected; this only ever gates the email.
     */
    private void notifyAssignedAgent(Ticket ticket, User agent) {
        if (!agent.isActive() || agent.getEmail() == null || agent.getEmail().isBlank()) {
            log.info("Skipping assignment email for ticket {} - agent {} is inactive or has no email on file",
                    ticket.getTicketNumber(), agent.getId());
            return;
        }
        if (!notificationSettingsService.isAgentAssignmentNotificationEnabled()) {
            return;
        }
        eventPublisher.publishEvent(new TicketNotificationEvent(ticket.getId(), agent.getEmail(), EmailTemplates.agentAssigned(ticket)));
    }

    private Ticket persistNewTicket(Ticket ticket, User createdBy) {
        // ticketNumber is derived from the DB-assigned id, which isn't known until the row
        // exists. Insert with a unique placeholder first, then update it to the real value.
        ticket.setTicketNumber(UUID.randomUUID().toString());
        Ticket saved = ticketRepository.save(ticket);
        saved.setTicketNumber(formatTicketNumber(saved.getId()));
        // Flush explicitly: @PreUpdate only runs when Hibernate actually flushes, and
        // that timing isn't guaranteed before this method returns otherwise, which would
        // leave the response DTO's updatedAt stale relative to what's persisted.
        saved = ticketRepository.saveAndFlush(saved);

        recordHistory(saved, "status", null, saved.getStatus().name(), createdBy);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> getTickets(TicketStatus status, TicketPriority priority, Long assignedAgentId, TicketSource source) {
        return ticketRepository.search(status, priority, assignedAgentId, source).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TicketResponse getTicketById(Long id) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + id));
        return toResponse(ticket);
    }

    public TicketResponse updateTicket(Long id, UpdateTicketRequest request, Long changedByUserId) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + id));

        User changedBy = resolveChangedBy(changedByUserId);

        User newAgent = null;
        if (request.assignedAgentId() != null) {
            newAgent = userRepository.findById(request.assignedAgentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Agent not found with id " + request.assignedAgentId()));
        }

        if (!Objects.equals(ticket.getStatus(), request.status())) {
            recordHistory(ticket, "status", ticket.getStatus().name(), request.status().name(), changedBy);
        }
        if (!Objects.equals(ticket.getPriority(), request.priority())) {
            recordHistory(ticket, "priority", ticket.getPriority().name(), request.priority().name(), changedBy);
        }
        Long oldAgentId = ticket.getAssignedAgent() != null ? ticket.getAssignedAgent().getId() : null;
        Long newAgentId = newAgent != null ? newAgent.getId() : null;
        boolean agentChanged = !Objects.equals(oldAgentId, newAgentId);
        if (agentChanged) {
            recordHistory(ticket, "assignedAgent",
                    oldAgentId != null ? String.valueOf(oldAgentId) : null,
                    newAgentId != null ? String.valueOf(newAgentId) : null, changedBy);
        }

        boolean newlyResolved = request.status() == TicketStatus.RESOLVED && ticket.getResolvedAt() == null;
        boolean newlyClosed = request.status() == TicketStatus.CLOSED && ticket.getClosedAt() == null;

        ticket.setSubject(request.subject());
        ticket.setDescription(request.description());
        ticket.setCategory(request.category());
        ticket.setPriority(request.priority());
        ticket.setStatus(request.status());
        ticket.setAssignedAgent(newAgent);

        if (newlyResolved) {
            ticket.setResolvedAt(Instant.now());
        }
        if (newlyClosed) {
            ticket.setClosedAt(Instant.now());
        }

        Ticket saved = ticketRepository.saveAndFlush(ticket);

        if (agentChanged && newAgent != null) {
            notifyAssignedAgent(saved, newAgent);
        }
        if (newlyResolved && notificationSettingsService.isCustomerResolvedNotificationEnabled()) {
            eventPublisher.publishEvent(new TicketNotificationEvent(saved.getId(), saved.getCustomer().getEmail(), EmailTemplates.ticketResolved(saved)));
        }
        if (newlyClosed && notificationSettingsService.isCustomerClosedNotificationEnabled()) {
            eventPublisher.publishEvent(new TicketNotificationEvent(saved.getId(), saved.getCustomer().getEmail(), EmailTemplates.ticketClosed(saved)));
        }

        return toResponse(saved);
    }

    public TicketResponse assignTicket(Long id, AssignTicketRequest request) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + id));

        User agent = userRepository.findById(request.assignedAgentId())
                .orElseThrow(() -> new ResourceNotFoundException("Agent not found with id " + request.assignedAgentId()));
        if (agent.getRole() != Role.SUPPORT_AGENT && agent.getRole() != Role.ADMIN) {
            throw new InvalidRequestException(
                    "User " + agent.getId() + " has role " + agent.getRole() + "; only SUPPORT_AGENT or ADMIN can be assigned a ticket");
        }

        User changedBy = resolveChangedBy(request.changedByUserId());

        Long oldAgentId = ticket.getAssignedAgent() != null ? ticket.getAssignedAgent().getId() : null;
        boolean agentChanged = !Objects.equals(oldAgentId, agent.getId());
        if (agentChanged) {
            recordHistory(ticket, "assignedAgent",
                    oldAgentId != null ? String.valueOf(oldAgentId) : null,
                    String.valueOf(agent.getId()), changedBy);
        }

        ticket.setAssignedAgent(agent);
        if (ticket.getStatus() == TicketStatus.OPEN) {
            recordHistory(ticket, "status", ticket.getStatus().name(), TicketStatus.ASSIGNED.name(), changedBy);
            ticket.setStatus(TicketStatus.ASSIGNED);
        }

        Ticket saved = ticketRepository.saveAndFlush(ticket);

        if (agentChanged) {
            notifyAssignedAgent(saved, agent);
            notificationService.notifyAgent(agent, saved, NotificationType.ASSIGNED,
                    "Ticket assigned to you", "%s - %s".formatted(saved.getTicketNumber(), saved.getSubject()));
        }

        return toResponse(saved);
    }

    public TicketResponse updateStatus(Long id, UpdateStatusRequest request) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + id));

        User changedBy = resolveChangedBy(request.changedByUserId());

        if (!Objects.equals(ticket.getStatus(), request.status())) {
            recordHistory(ticket, "status", ticket.getStatus().name(), request.status().name(), changedBy);
            ticket.setStatus(request.status());
        }

        boolean newlyResolved = request.status() == TicketStatus.RESOLVED && ticket.getResolvedAt() == null;
        boolean newlyClosed = request.status() == TicketStatus.CLOSED && ticket.getClosedAt() == null;

        if (newlyResolved) {
            ticket.setResolvedAt(Instant.now());
        }
        if (newlyClosed) {
            ticket.setClosedAt(Instant.now());
        }

        Ticket saved = ticketRepository.saveAndFlush(ticket);

        if (newlyResolved && notificationSettingsService.isCustomerResolvedNotificationEnabled()) {
            eventPublisher.publishEvent(new TicketNotificationEvent(saved.getId(), saved.getCustomer().getEmail(), EmailTemplates.ticketResolved(saved)));
        }
        if (newlyClosed && notificationSettingsService.isCustomerClosedNotificationEnabled()) {
            eventPublisher.publishEvent(new TicketNotificationEvent(saved.getId(), saved.getCustomer().getEmail(), EmailTemplates.ticketClosed(saved)));
        }

        return toResponse(saved);
    }

    public TicketResponse updatePriority(Long id, UpdatePriorityRequest request) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + id));

        User changedBy = resolveChangedBy(request.changedByUserId());

        if (!Objects.equals(ticket.getPriority(), request.priority())) {
            recordHistory(ticket, "priority", ticket.getPriority().name(), request.priority().name(), changedBy);
            ticket.setPriority(request.priority());
        }

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        return toResponse(saved);
    }

    /**
     * A single ticket-level "has anyone looked at this" flag (not per-agent) - see
     * {@link Ticket#isRead()}'s javadoc. Deliberately not routed through {@link #recordHistory}:
     * this is view-state, not a change to the ticket's own substance, so it shouldn't clutter the
     * agent-facing activity timeline the way a status/priority/assignment change does.
     */
    public TicketResponse updateReadStatus(Long id, UpdateReadStatusRequest request) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + id));
        ticket.setRead(request.read());
        Ticket saved = ticketRepository.saveAndFlush(ticket);
        return toResponse(saved);
    }

    /**
     * Permanently deletes a ticket and everything that references it. No entity in this codebase
     * cascades deletes (no {@code @OneToMany} on {@link Ticket}, no {@code ON DELETE CASCADE} in
     * the generated schema), so every dependent row has to be removed explicitly, in FK dependency
     * order, before the ticket row itself - otherwise the final delete fails with a constraint
     * violation. {@code possibleDuplicateOfTicketId} is a self-reference on this same table (one
     * ticket can point at another as a "possible duplicate" hint) and is cleared on any other
     * ticket pointing at this one for the same reason.
     *
     * <p>Attachment BLOBs in storage are intentionally NOT deleted here - only their DB metadata
     * rows - to avoid adding an external storage call (and its failure modes) to a destructive,
     * irreversible admin action. A stray orphaned blob is a minor storage cost, not a correctness
     * or security issue.
     *
     * <p>Callers are responsible for the admin-only check (see {@code TicketController}) - this
     * method itself has no authorization opinion, matching every other method on this service.
     */
    public void deleteTicket(Long id) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + id));

        log.warn("Deleting ticket {} ({}) and all its associated data - this is a permanent, irreversible action",
                ticket.getTicketNumber(), id);

        ticketRepository.clearPossibleDuplicateReferencesTo(id);
        ticketCorrelationLogRepository.deleteByMatchedTicketId(id);
        processedInboundEmailRepository.deleteByTicketId(id);
        notificationRepository.deleteByTicketId(id);
        ticketReporterRepository.deleteByTicketId(id);
        emailLogRepository.deleteByTicketId(id);
        ticketAttachmentRepository.deleteByTicketId(id);
        ticketHistoryRepository.deleteByTicketId(id);
        ticketCommentRepository.deleteByTicketId(id);
        ticketRepository.delete(ticket);
    }

    public CommentResponse addComment(Long ticketId, CreateCommentRequest request) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + ticketId));
        User author = userRepository.findById(request.authorId())
                .orElseThrow(() -> new ResourceNotFoundException("Author not found with id " + request.authorId()));

        TicketComment comment = new TicketComment();
        comment.setTicket(ticket);
        comment.setAuthor(author);
        comment.setContent(request.message());
        comment.setIsInternal(request.isInternal());
        comment.setDirection(MessageDirection.OUTBOUND);
        comment.setMessageType(request.isInternal() ? MessageType.INTERNAL_NOTE : MessageType.PUBLIC_REPLY);

        TicketComment saved = ticketCommentRepository.save(comment);
        recordHistory(ticket, "comment", null, request.isInternal() ? "internal note" : "public reply", author);

        boolean isAgentPublicReply = !request.isInternal()
                && (author.getRole() == Role.SUPPORT_AGENT || author.getRole() == Role.ADMIN);
        if (isAgentPublicReply) {
            // A public reply is meaningful new activity on this ticket even though none of its
            // own fields changed - touch() + save so it sorts to the top of updatedAt-ordered
            // ticket lists.
            ticket.touch();
            ticketRepository.save(ticket);
        }
        if (isAgentPublicReply && notificationSettingsService.isCustomerAgentReplyNotificationEnabled()) {
            eventPublisher.publishEvent(new TicketNotificationEvent(ticket.getId(), ticket.getCustomer().getEmail(), EmailTemplates.publicReply(ticket, saved)));
        }

        return toCommentResponse(saved);
    }

    /**
     * Records an inbound customer email as a public conversation entry - used only by
     * EmailToTicketService's reply-to-existing-ticket path, never from the controller (an HTTP
     * caller always goes through {@link #addComment}, always as the authenticated agent/admin).
     * Kept separate from addComment rather than overloading its DTO: the fields here
     * (provider message/conversation ids) are Graph-specific plumbing an agent-composed reply
     * never has, and don't belong on a public request DTO meant for JSON binding from the UI.
     *
     * A customer replying to a RESOLVED/CLOSED ticket reopens it to OPEN first - this is also
     * what the resolved-ticket email already promises the customer ("reply and we'll reopen it").
     */
    public CommentResponse recordInboundEmailMessage(Long ticketId, User customer, String content,
                                                      String providerMessageId, String providerConversationId) {
        return recordInboundEmailMessage(ticketId, customer, content, providerMessageId, providerConversationId, null);
    }

    /**
     * Same as the overload above, plus {@code senderDisplayName} - see
     * {@link #createTicketFromEmail(User, String, String, String, String, String, Long, String)}'s
     * javadoc for why this exists.
     */
    public CommentResponse recordInboundEmailMessage(Long ticketId, User customer, String content,
                                                      String providerMessageId, String providerConversationId,
                                                      String senderDisplayName) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + ticketId));

        if (ticket.getStatus() == TicketStatus.RESOLVED || ticket.getStatus() == TicketStatus.CLOSED) {
            TicketStatus oldStatus = ticket.getStatus();
            ticket.setStatus(TicketStatus.OPEN);
            ticket.setRead(false);
            ticket = ticketRepository.saveAndFlush(ticket);
            recordHistory(ticket, "status", oldStatus.name(), TicketStatus.OPEN.name(), customer);
        } else {
            // Reopening above already bumps updatedAt via @PreUpdate (status is a changed field);
            // the common case - replying while already OPEN/ASSIGNED/IN_PROGRESS - touches no
            // other ticket field, so it needs an explicit touch() to surface as new activity.
            // Also marks it unread - a new customer reply nobody has triaged yet.
            ticket.touch();
            ticket.setRead(false);
            ticketRepository.save(ticket);
        }

        TicketComment saved = recordInboundEmailComment(ticket, customer, content, providerMessageId, providerConversationId, senderDisplayName);
        recordHistory(ticket, "customerReply", null, "email", customer);

        return toCommentResponse(saved);
    }

    /**
     * Persists one inbound email (new-ticket's opening message, a reply, or a correlated
     * additional reporter's message) as a public {@link TicketComment} - the single mechanism by
     * which every raw inbound email body is preserved verbatim on a ticket's conversation,
     * regardless of which of the three callers above it came from.
     */
    private TicketComment recordInboundEmailComment(Ticket ticket, User author, String content,
                                                      String providerMessageId, String providerConversationId,
                                                      String senderDisplayName) {
        TicketComment comment = new TicketComment();
        comment.setTicket(ticket);
        comment.setAuthor(author);
        comment.setContent(content);
        comment.setIsInternal(false);
        comment.setDirection(MessageDirection.INBOUND);
        comment.setMessageType(MessageType.EMAIL);
        comment.setProviderMessageId(providerMessageId);
        comment.setProviderConversationId(providerConversationId);
        comment.setSenderDisplayName(senderDisplayName);
        return ticketCommentRepository.save(comment);
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> getComments(Long ticketId) {
        if (!ticketRepository.existsById(ticketId)) {
            throw new ResourceNotFoundException("Ticket not found with id " + ticketId);
        }
        return ticketCommentRepository.findByTicketIdOrderByCreatedAtAsc(ticketId).stream()
                .map(this::toCommentResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TicketHistoryResponse> getHistory(Long ticketId) {
        if (!ticketRepository.existsById(ticketId)) {
            throw new ResourceNotFoundException("Ticket not found with id " + ticketId);
        }
        return ticketHistoryRepository.findByTicketIdOrderByChangedAtAsc(ticketId).stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EmailLogResponse> getEmailLogs(Long ticketId) {
        if (!ticketRepository.existsById(ticketId)) {
            throw new ResourceNotFoundException("Ticket not found with id " + ticketId);
        }
        return emailLogRepository.findByTicketIdOrderByCreatedAtDesc(ticketId).stream()
                .map(this::toEmailLogResponse)
                .toList();
    }

    private EmailLogResponse toEmailLogResponse(EmailLog emailLog) {
        return new EmailLogResponse(
                emailLog.getId(),
                emailLog.getRecipientEmail(),
                emailLog.getSubject(),
                emailLog.getStatus(),
                emailLog.getErrorMessage(),
                emailLog.getCreatedAt(),
                emailLog.getSentAt()
        );
    }

    private User resolveChangedBy(Long changedByUserId) {
        if (changedByUserId == null) {
            return null;
        }
        return userRepository.findById(changedByUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + changedByUserId));
    }

    private void recordHistory(Ticket ticket, String field, String oldValue, String newValue, User changedBy) {
        TicketHistory history = new TicketHistory();
        history.setTicket(ticket);
        history.setFieldChanged(field);
        history.setOldValue(oldValue);
        history.setNewValue(newValue);
        history.setChangedBy(changedBy);
        ticketHistoryRepository.save(history);
    }

    private String formatTicketNumber(Long id) {
        return String.format("TKT-%06d", id);
    }

    private TicketResponse toResponse(Ticket ticket) {
        List<ReporterSummaryResponse> additionalReporters = ticketReporterRepository
                .findByTicketIdOrderByReportedAtAsc(ticket.getId()).stream()
                .map(r -> new ReporterSummaryResponse(r.getReporter().getId(), r.getReporter().getName(),
                        r.getReporter().getEmail(), r.getReportedAt()))
                .toList();

        String possibleDuplicateOfTicketNumber = null;
        if (ticket.getPossibleDuplicateOfTicketId() != null) {
            possibleDuplicateOfTicketNumber = ticketRepository.findById(ticket.getPossibleDuplicateOfTicketId())
                    .map(Ticket::getTicketNumber)
                    .orElse(null);
        }

        return new TicketResponse(
                ticket.getId(),
                ticket.getTicketNumber(),
                ticket.getSubject(),
                ticket.getDescription(),
                toUserSummary(ticket.getCustomer()),
                toUserSummary(ticket.getAssignedAgent()),
                ticket.getCategory(),
                ticket.getPriority(),
                ticket.getStatus(),
                ticket.getSource(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getResolvedAt(),
                ticket.getClosedAt(),
                additionalReporters.size(),
                additionalReporters,
                ticket.getPossibleDuplicateOfTicketId(),
                possibleDuplicateOfTicketNumber,
                ticket.isRead()
        );
    }

    private UserSummaryResponse toUserSummary(User user) {
        if (user == null) {
            return null;
        }
        return new UserSummaryResponse(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }

    private CommentResponse toCommentResponse(TicketComment comment) {
        return new CommentResponse(
                comment.getId(),
                toCommentAuthorSummary(comment),
                comment.getContent(),
                comment.isInternal(),
                comment.getDirection(),
                comment.getMessageType(),
                comment.getCreatedAt()
        );
    }

    /**
     * The author summary shown for one specific comment. Normally identical to
     * {@code toUserSummary(comment.getAuthor())} - but when a {@code senderDisplayName} override
     * was captured for this message (see {@link TicketComment#getSenderDisplayName()}), its
     * {@code name} is substituted so each message shows its own actual sender, while {@code id}/
     * {@code email}/{@code role} still reflect the real linked User record.
     */
    private UserSummaryResponse toCommentAuthorSummary(TicketComment comment) {
        UserSummaryResponse author = toUserSummary(comment.getAuthor());
        String override = comment.getSenderDisplayName();
        if (author == null || override == null || override.isBlank()) {
            return author;
        }
        return new UserSummaryResponse(author.id(), override, author.email(), author.role());
    }

    private TicketHistoryResponse toHistoryResponse(TicketHistory history) {
        return new TicketHistoryResponse(
                history.getId(),
                history.getFieldChanged(),
                history.getOldValue(),
                history.getNewValue(),
                toUserSummary(history.getChangedBy()),
                history.getChangedAt()
        );
    }
}
