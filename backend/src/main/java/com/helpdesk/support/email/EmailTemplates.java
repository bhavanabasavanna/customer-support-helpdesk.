package com.helpdesk.support.email;

import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.TicketComment;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.lib.HtmlEscape;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the HTML/subject pairs for every notification email. Kept table-based with inline
 * styles only, since most email clients strip <style> blocks and modern CSS.
 */
public final class EmailTemplates {

    private EmailTemplates() {
    }

    // Every customer-facing subject below carries "[TKT-xxxxxx] <original ticket subject>" -
    // not just the ticket number - so that whatever the customer's mail client does when they
    // hit reply (typically prepending "Re:"), the bracketed reference is still present and
    // EmailToTicketService's subject-based fallback matching can find it. This is a fallback
    // only: conversationId (recorded on the ticket when first created) is tried first and is
    // what makes reply-threading actually reliable; the subject text is just the visible,
    // explainable backstop when that metadata isn't available.
    public static EmailContent ticketCreated(Ticket ticket) {
        String subject = "[%s] %s".formatted(ticket.getTicketNumber(), ticket.getSubject());
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("Ticket number", ticket.getTicketNumber());
        fields.put("Subject", ticket.getSubject());
        fields.put("Priority", ticket.getPriority().name());
        fields.put("Status", ticket.getStatus().name());
        String body = wrap(
                "We've received your support request",
                "<p>Thanks for reaching out. Your ticket has been logged and a member of our support team will be with you shortly.</p>"
                        + fieldsTable(fields));
        return new EmailContent(subject, body);
    }

    public static EmailContent newTicketAdminAlert(Ticket ticket) {
        String subject = "[%s] New ticket created".formatted(ticket.getTicketNumber());
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("Ticket number", ticket.getTicketNumber());
        fields.put("Requester", ticket.getCustomer().getEmail());
        fields.put("Subject", ticket.getSubject());
        fields.put("Status", ticket.getStatus().name());
        String body = wrap(
                "A new ticket was created automatically",
                "<p>A customer email created a new support ticket.</p>" + fieldsTable(fields));
        return new EmailContent(subject, body);
    }

    /**
     * The agent this is emailed to is always {@code ticket.getAssignedAgent()} - every call site
     * (manual assign, reassignment, round-robin auto-assignment) sets it on the ticket before
     * saving, and before building this template, so it's always the just-assigned agent, never
     * the previous one.
     */
    public static EmailContent agentAssigned(Ticket ticket) {
        String subject = "Ticket %s assigned to you".formatted(ticket.getTicketNumber());
        String agentName = ticket.getAssignedAgent() != null ? ticket.getAssignedAgent().getName() : "there";
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("Subject", ticket.getSubject());
        fields.put("Priority", ticket.getPriority().name());
        fields.put("Status", ticket.getStatus().name());
        String body = wrap(
                "A ticket has been assigned to you",
                "<p>Hello " + HtmlEscape.escape(agentName) + ",</p>"
                        + "<p>Ticket " + HtmlEscape.escape(ticket.getTicketNumber()) + " has been assigned to you.</p>"
                        + fieldsTable(fields)
                        + "<p>Please log in to the Helpdesk application to review the ticket.</p>"
                        + "<p>Regards,<br/>Support Desk</p>");
        return new EmailContent(subject, body);
    }

    public static EmailContent publicReply(Ticket ticket, TicketComment comment) {
        String subject = "[%s] %s".formatted(ticket.getTicketNumber(), ticket.getSubject());
        String body = wrap(
                "You have a new reply",
                "<p><strong>" + HtmlEscape.escape(comment.getAuthor().getName()) + "</strong> replied to your ticket "
                        + HtmlEscape.escape(ticket.getTicketNumber()) + ":</p>"
                        + "<blockquote style=\"margin:0 0 16px 0;padding:12px 16px;background:#f8fafc;"
                        + "border-left:3px solid #6366f1;color:#334155;font-size:14px;\">"
                        + HtmlEscape.escape(comment.getContent()).replace("\n", "<br/>")
                        + "</blockquote>");
        return new EmailContent(subject, body);
    }

    public static EmailContent ticketResolved(Ticket ticket) {
        String subject = "[%s] %s".formatted(ticket.getTicketNumber(), ticket.getSubject());
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("Ticket number", ticket.getTicketNumber());
        fields.put("Subject", ticket.getSubject());
        fields.put("Status", ticket.getStatus().name());
        String body = wrap(
                "Your ticket has been resolved",
                "<p>Good news - our support team has marked your ticket as resolved. If the issue isn't "
                        + "fully fixed, just reply and we'll reopen it.</p>" + fieldsTable(fields));
        return new EmailContent(subject, body);
    }

    public static EmailContent ticketClosed(Ticket ticket) {
        String subject = "[%s] %s".formatted(ticket.getTicketNumber(), ticket.getSubject());
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("Ticket number", ticket.getTicketNumber());
        fields.put("Subject", ticket.getSubject());
        fields.put("Status", ticket.getStatus().name());
        String body = wrap(
                "Your ticket has been closed",
                "<p>This support ticket is now closed. Thanks for reaching out, and let us know if you "
                        + "need anything else.</p>" + fieldsTable(fields));
        return new EmailContent(subject, body);
    }

    /**
     * {@code invitationLink} is a full, absolute URL (built by the caller from
     * AppFrontendProperties + the one-time raw token) - never a token or secret embedded in a
     * way that would need escaping beyond the standard HTML-attribute escaping already applied.
     */
    public static EmailContent agentInvitation(User agent, String invitationLink) {
        String subject = "You've been invited to Helpdesk";
        String safeLink = HtmlEscape.escape(invitationLink);
        String body = wrap(
                "You've been invited to Helpdesk",
                "<p>Hello " + HtmlEscape.escape(agent.getName()) + ",</p>"
                        + "<p>You have been added as a support agent in Helpdesk.</p>"
                        + "<p>Click the button below to activate your account and create your password:</p>"
                        + "<p style=\"margin:24px 0;\"><a href=\"" + safeLink + "\" "
                        + "style=\"background:#4f46e5;color:#ffffff;padding:10px 22px;border-radius:6px;"
                        + "text-decoration:none;font-weight:600;display:inline-block;\">Activate Account</a></p>"
                        + "<p style=\"font-size:13px;color:#64748b;\">Or copy and paste this link into your browser:<br/>"
                        + "<a href=\"" + safeLink + "\">" + safeLink + "</a></p>"
                        + "<p>This invitation expires in 24 hours.</p>"
                        + "<p style=\"font-size:13px;color:#64748b;\">If you were not expecting this invitation, "
                        + "you can safely ignore this email.</p>");
        return new EmailContent(subject, body);
    }

    /**
     * Sent to an ADDITIONAL reporter whose separate email was linked (by TicketCorrelationService)
     * to an already-existing ticket, instead of spawning a new one. Deliberately references ONLY
     * this ticket's number/subject/status - never the primary requester's identity, any other
     * reporter, or conversation content - so one customer's report can never leak another's
     * information through this email.
     */
    public static EmailContent reportLinkedToExistingTicket(Ticket ticket) {
        String subject = "Re: Ticket %s - %s".formatted(ticket.getTicketNumber(), ticket.getSubject());
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("Ticket number", ticket.getTicketNumber());
        fields.put("Subject", ticket.getSubject());
        fields.put("Status", ticket.getStatus().name());
        String body = wrap(
                "We received your report",
                "<p>Hi,</p>"
                        + "<p>We received your report. Your issue appears related to an existing support case:</p>"
                        + fieldsTable(fields)
                        + "<p>Our support team is already investigating it. You will receive updates through this ticket.</p>");
        return new EmailContent(subject, body);
    }

    private static String fieldsTable(Map<String, String> fields) {
        StringBuilder rows = new StringBuilder();
        fields.forEach((label, value) -> rows.append(
                "<tr>"
                        + "<td style=\"padding:6px 12px 6px 0;color:#64748b;font-size:13px;white-space:nowrap;\">" + HtmlEscape.escape(label) + "</td>"
                        + "<td style=\"padding:6px 0;color:#0f172a;font-size:13px;font-weight:600;\">" + HtmlEscape.escape(value) + "</td>"
                        + "</tr>"));
        return "<table style=\"border-collapse:collapse;margin-top:8px;\">" + rows + "</table>";
    }

    private static String wrap(String heading, String contentHtml) {
        return "<div style=\"font-family:Arial,Helvetica,sans-serif;max-width:560px;margin:0 auto;\">"
                + "<div style=\"background:#4f46e5;padding:16px 24px;border-radius:8px 8px 0 0;\">"
                + "<span style=\"color:#ffffff;font-size:16px;font-weight:600;\">Helpdesk Support</span>"
                + "</div>"
                + "<div style=\"border:1px solid #e2e8f0;border-top:none;padding:24px;border-radius:0 0 8px 8px;\">"
                + "<h2 style=\"margin:0 0 12px 0;font-size:18px;color:#0f172a;\">" + HtmlEscape.escape(heading) + "</h2>"
                + contentHtml
                + "</div>"
                + "<p style=\"font-size:12px;color:#94a3b8;margin-top:16px;\">This is an automated message from the "
                + "Helpdesk support system. Please do not reply directly to this email.</p>"
                + "</div>";
    }
}
