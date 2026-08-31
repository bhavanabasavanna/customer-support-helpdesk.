package com.helpdesk.support.service;

import com.helpdesk.support.dto.response.NotificationResponse;
import com.helpdesk.support.entity.Notification;
import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.NotificationType;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.exception.ForbiddenException;
import com.helpdesk.support.exception.ResourceNotFoundException;
import com.helpdesk.support.repository.NotificationRepository;
import com.helpdesk.support.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * In-app notifications. Deliberately a plain synchronous write in the caller's own transaction -
 * see {@link com.helpdesk.support.entity.Notification}'s javadoc for why this doesn't need the
 * AFTER_COMMIT/REQUIRES_NEW isolation the email pipeline needs.
 */
@Service
@Transactional
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    /**
     * Writes one notification per ADMIN user and returns exactly that list, so callers that also
     * need to email those same admins (TicketService, for the new-ticket alert) don't have to
     * query for them a second time.
     */
    public List<User> notifyAdmins(Ticket ticket, String title, String message) {
        List<User> admins = userRepository.findByRole(Role.ADMIN);
        for (User admin : admins) {
            save(admin, NotificationType.NEW_TICKET, title, message, ticket);
        }
        return admins;
    }

    public void notifyAgent(User agent, Ticket ticket, NotificationType type, String title, String message) {
        save(agent, type, title, message, ticket);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> list(Long recipientUserId) {
        return notificationRepository.findByRecipientIdOrderByCreatedAtDesc(recipientUserId).stream()
                .map(this::toResponse)
                .toList();
    }

    public NotificationResponse markRead(Long recipientUserId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, recipientUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id " + notificationId));
        // findByIdAndRecipientId already scopes to the caller, but this failure mode (notification
        // exists, just not yours) is worth a distinct message if that scoping is ever loosened.
        if (!notification.getRecipient().getId().equals(recipientUserId)) {
            throw new ForbiddenException("This notification does not belong to you");
        }
        notification.setRead(true);
        return toResponse(notificationRepository.save(notification));
    }

    private void save(User recipient, NotificationType type, String title, String message, Ticket ticket) {
        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setTicket(ticket);
        notificationRepository.save(notification);
    }

    private NotificationResponse toResponse(Notification notification) {
        Ticket ticket = notification.getTicket();
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                ticket != null ? ticket.getId() : null,
                ticket != null ? ticket.getTicketNumber() : null,
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
