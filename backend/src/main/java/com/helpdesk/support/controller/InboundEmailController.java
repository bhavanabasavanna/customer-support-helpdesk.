package com.helpdesk.support.controller;

import com.helpdesk.support.service.EmailPollResult;
import com.helpdesk.support.service.EmailToTicketService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A manual trigger for local testing/demoing: runs the exact same
 * {@link EmailToTicketService#processNewEmails()} the scheduled poller calls, without waiting
 * for the poll interval. Useful once real Gmail/Graph credentials are configured and you want to
 * see a just-sent test email turn into a ticket immediately rather than waiting up to a minute.
 * The response is a safe summary only - see {@link EmailPollResult} - never a message body,
 * sender address, or subject.
 */
@RestController
@RequestMapping("/api/inbound-email")
public class InboundEmailController {

    private final EmailToTicketService emailToTicketService;

    public InboundEmailController(EmailToTicketService emailToTicketService) {
        this.emailToTicketService = emailToTicketService;
    }

    @PostMapping("/poll")
    public ResponseEntity<EmailPollResult> pollNow() {
        return ResponseEntity.ok(emailToTicketService.processNewEmails());
    }
}
