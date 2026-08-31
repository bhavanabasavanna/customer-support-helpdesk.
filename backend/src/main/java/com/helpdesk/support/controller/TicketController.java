package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.request.AssignTicketRequest;
import com.helpdesk.support.dto.request.CreateCommentRequest;
import com.helpdesk.support.dto.request.CreateTicketRequest;
import com.helpdesk.support.dto.request.UpdatePriorityRequest;
import com.helpdesk.support.dto.request.UpdateReadStatusRequest;
import com.helpdesk.support.dto.request.UpdateStatusRequest;
import com.helpdesk.support.dto.request.UpdateTicketRequest;
import com.helpdesk.support.dto.response.CommentResponse;
import com.helpdesk.support.dto.response.EmailLogResponse;
import com.helpdesk.support.dto.response.TicketHistoryResponse;
import com.helpdesk.support.dto.response.TicketResponse;
import com.helpdesk.support.entity.enums.TicketPriority;
import com.helpdesk.support.entity.enums.TicketSource;
import com.helpdesk.support.entity.enums.TicketStatus;
import com.helpdesk.support.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @PostMapping
    public ResponseEntity<TicketResponse> createTicket(@Valid @RequestBody CreateTicketRequest request) {
        Long createdByUserId = CurrentUserContext.require().id();
        TicketResponse response = ticketService.createTicket(request, createdByUserId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<TicketResponse>> getTickets(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false) Long assignedAgentId,
            @RequestParam(required = false) TicketSource source) {
        return ResponseEntity.ok(ticketService.getTickets(status, priority, assignedAgentId, source));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TicketResponse> getTicketById(@PathVariable Long id) {
        return ResponseEntity.ok(ticketService.getTicketById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TicketResponse> updateTicket(@PathVariable Long id,
                                                         @Valid @RequestBody UpdateTicketRequest request) {
        Long changedByUserId = CurrentUserContext.require().id();
        return ResponseEntity.ok(ticketService.updateTicket(id, request, changedByUserId));
    }

    @PatchMapping("/{id}/assign")
    public ResponseEntity<TicketResponse> assignTicket(@PathVariable Long id,
                                                         @Valid @RequestBody AssignTicketRequest request) {
        // changedByUserId always comes from the authenticated caller, never the request body -
        // otherwise any client could attribute an action to an arbitrary other user.
        Long changedByUserId = CurrentUserContext.require().id();
        AssignTicketRequest trusted = new AssignTicketRequest(request.assignedAgentId(), changedByUserId);
        return ResponseEntity.ok(ticketService.assignTicket(id, trusted));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<TicketResponse> updateStatus(@PathVariable Long id,
                                                         @Valid @RequestBody UpdateStatusRequest request) {
        Long changedByUserId = CurrentUserContext.require().id();
        UpdateStatusRequest trusted = new UpdateStatusRequest(request.status(), changedByUserId);
        return ResponseEntity.ok(ticketService.updateStatus(id, trusted));
    }

    @PatchMapping("/{id}/priority")
    public ResponseEntity<TicketResponse> updatePriority(@PathVariable Long id,
                                                           @Valid @RequestBody UpdatePriorityRequest request) {
        Long changedByUserId = CurrentUserContext.require().id();
        UpdatePriorityRequest trusted = new UpdatePriorityRequest(request.priority(), changedByUserId);
        return ResponseEntity.ok(ticketService.updatePriority(id, trusted));
    }

    @PatchMapping("/{id}/read-status")
    public ResponseEntity<TicketResponse> updateReadStatus(@PathVariable Long id,
                                                             @Valid @RequestBody UpdateReadStatusRequest request) {
        CurrentUserContext.require();
        return ResponseEntity.ok(ticketService.updateReadStatus(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTicket(@PathVariable Long id) {
        CurrentUserContext.requireAdmin();
        ticketService.deleteTicket(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/comments")
    public ResponseEntity<CommentResponse> addComment(@PathVariable Long id,
                                                        @Valid @RequestBody CreateCommentRequest request) {
        // authorId always comes from the authenticated caller for HTTP-submitted comments -
        // EmailToTicketService is the only other caller of TicketService.addComment, and it
        // legitimately sets a customer's id for an inbound reply, but that path never goes
        // through this controller.
        Long authorId = CurrentUserContext.require().id();
        CreateCommentRequest trusted = new CreateCommentRequest(authorId, request.message(), request.isInternal());
        CommentResponse response = ticketService.addComment(id, trusted);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}/comments")
    public ResponseEntity<List<CommentResponse>> getComments(@PathVariable Long id) {
        return ResponseEntity.ok(ticketService.getComments(id));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<TicketHistoryResponse>> getHistory(@PathVariable Long id) {
        return ResponseEntity.ok(ticketService.getHistory(id));
    }

    @GetMapping("/{id}/email-logs")
    public ResponseEntity<List<EmailLogResponse>> getEmailLogs(@PathVariable Long id) {
        return ResponseEntity.ok(ticketService.getEmailLogs(id));
    }
}
