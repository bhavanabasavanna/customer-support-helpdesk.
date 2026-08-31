package com.helpdesk.support.service;

import com.helpdesk.support.config.AttachmentProperties;
import com.helpdesk.support.dto.response.AttachmentResponse;
import com.helpdesk.support.dto.response.UserSummaryResponse;
import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.TicketAttachment;
import com.helpdesk.support.entity.TicketHistory;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.exception.InvalidRequestException;
import com.helpdesk.support.exception.ResourceNotFoundException;
import com.helpdesk.support.repository.TicketAttachmentRepository;
import com.helpdesk.support.repository.TicketHistoryRepository;
import com.helpdesk.support.repository.TicketRepository;
import com.helpdesk.support.repository.UserRepository;
import com.helpdesk.support.storage.BlobContent;
import com.helpdesk.support.storage.BlobStorageService;
import com.helpdesk.support.storage.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class TicketAttachmentService {

    private static final Logger log = LoggerFactory.getLogger(TicketAttachmentService.class);

    private static final Map<String, List<String>> EXTENSIONS_BY_CONTENT_TYPE = Map.of(
            "application/pdf", List.of("pdf"),
            "image/png", List.of("png"),
            "image/jpeg", List.of("jpg", "jpeg"),
            "text/plain", List.of("txt"),
            "text/csv", List.of("csv"),
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", List.of("docx"),
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", List.of("xlsx")
    );

    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final TicketAttachmentRepository attachmentRepository;
    private final TicketHistoryRepository ticketHistoryRepository;
    private final BlobStorageService blobStorageService;
    private final AttachmentProperties attachmentProperties;

    public TicketAttachmentService(TicketRepository ticketRepository,
                                    UserRepository userRepository,
                                    TicketAttachmentRepository attachmentRepository,
                                    TicketHistoryRepository ticketHistoryRepository,
                                    BlobStorageService blobStorageService,
                                    AttachmentProperties attachmentProperties) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.attachmentRepository = attachmentRepository;
        this.ticketHistoryRepository = ticketHistoryRepository;
        this.blobStorageService = blobStorageService;
        this.attachmentProperties = attachmentProperties;
    }

    public AttachmentResponse uploadAttachment(Long ticketId, MultipartFile file, Long uploadedByUserId) {
        if (file.isEmpty()) {
            throw new InvalidRequestException("The uploaded file is empty");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (Exception e) {
            throw new InvalidRequestException("Could not read the uploaded file");
        }
        return attachFromBytes(ticketId, file.getOriginalFilename(), file.getContentType(), content, uploadedByUserId);
    }

    /**
     * Same validation, storage, and metadata persistence as {@link #uploadAttachment}, but for
     * bytes that didn't arrive as a multipart upload - specifically, attachments pulled from an
     * inbound support email (see EmailToTicketService). Kept on this service, not duplicated,
     * so both entry points share one allow-list, one size limit, and one orphaned-blob cleanup
     * path.
     */
    public AttachmentResponse attachFromBytes(Long ticketId, String fileName, String contentType, byte[] content, Long uploadedByUserId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id " + ticketId));

        User uploadedBy = null;
        if (uploadedByUserId != null) {
            uploadedBy = userRepository.findById(uploadedByUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + uploadedByUserId));
        }

        String extension = validate(contentType, content.length, fileName);
        String blobName = "ticket-%d/%s.%s".formatted(ticketId, UUID.randomUUID(), extension);

        try {
            blobStorageService.upload(blobName, contentType, content);
        } catch (Exception e) {
            throw new StorageException("Could not upload the file. Please try again.", e);
        }

        TicketAttachment attachment = new TicketAttachment();
        attachment.setTicket(ticket);
        attachment.setUploadedBy(uploadedBy);
        attachment.setFileName(fileName);
        attachment.setContentType(contentType);
        attachment.setFileSize((long) content.length);
        attachment.setStoragePath(blobName);

        try {
            TicketAttachment saved = attachmentRepository.save(attachment);
            recordHistory(ticket, fileName, uploadedBy);
            return toResponse(saved);
        } catch (RuntimeException e) {
            // The blob is already in storage but has no metadata row pointing to it - clean it
            // up so it doesn't linger as an orphan. Best-effort: log and move on if this fails too.
            try {
                blobStorageService.delete(blobName);
            } catch (Exception cleanupFailure) {
                log.warn("Failed to clean up orphaned blob {} after a database error", blobName, cleanupFailure);
            }
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> listAttachments(Long ticketId) {
        if (!ticketRepository.existsById(ticketId)) {
            throw new ResourceNotFoundException("Ticket not found with id " + ticketId);
        }
        return attachmentRepository.findByTicketIdOrderByCreatedAtAsc(ticketId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AttachmentDownload downloadAttachment(Long ticketId, Long attachmentId) {
        TicketAttachment attachment = attachmentRepository.findByIdAndTicketId(attachmentId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Attachment not found with id " + attachmentId + " for ticket " + ticketId));

        BlobContent content = blobStorageService.download(attachment.getStoragePath());
        return new AttachmentDownload(attachment.getFileName(), attachment.getContentType(), content.data());
    }

    public void deleteAttachment(Long ticketId, Long attachmentId) {
        TicketAttachment attachment = attachmentRepository.findByIdAndTicketId(attachmentId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Attachment not found with id " + attachmentId + " for ticket " + ticketId));

        // Delete the metadata first: if blob deletion below fails, we're left with an
        // invisible orphaned blob (harmless) rather than a metadata row pointing at a blob
        // that's already gone (a broken download link the user would actually hit).
        attachmentRepository.delete(attachment);
        try {
            blobStorageService.delete(attachment.getStoragePath());
        } catch (Exception e) {
            log.warn("Failed to delete blob {} after removing its attachment record", attachment.getStoragePath(), e);
        }
    }

    private void recordHistory(Ticket ticket, String fileName, User uploadedBy) {
        TicketHistory history = new TicketHistory();
        history.setTicket(ticket);
        history.setFieldChanged("attachment");
        history.setNewValue(fileName);
        history.setChangedBy(uploadedBy);
        ticketHistoryRepository.save(history);
    }

    private String validate(String contentType, long size, String originalFilename) {
        if (size <= 0) {
            throw new InvalidRequestException("The uploaded file is empty");
        }
        if (size > attachmentProperties.getMaxFileSize().toBytes()) {
            throw new InvalidRequestException(
                    "File exceeds the maximum allowed size of " + attachmentProperties.getMaxFileSize().toMegabytes() + " MB");
        }

        List<String> validExtensions = contentType != null ? EXTENSIONS_BY_CONTENT_TYPE.get(contentType) : null;
        if (contentType == null || !attachmentProperties.getAllowedContentTypes().contains(contentType) || validExtensions == null) {
            throw new InvalidRequestException("Unsupported file type: " + contentType);
        }

        String actualExtension = extensionOf(originalFilename);
        if (actualExtension == null || !validExtensions.contains(actualExtension)) {
            throw new InvalidRequestException(
                    "File extension does not match its content type (expected ." + validExtensions.get(0) + ")");
        }

        return actualExtension;
    }

    private String extensionOf(String filename) {
        if (filename == null) {
            return null;
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return null;
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private AttachmentResponse toResponse(TicketAttachment attachment) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getFileName(),
                attachment.getContentType(),
                attachment.getFileSize(),
                toUserSummary(attachment.getUploadedBy()),
                attachment.getCreatedAt()
        );
    }

    private UserSummaryResponse toUserSummary(User user) {
        if (user == null) {
            return null;
        }
        return new UserSummaryResponse(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }
}
