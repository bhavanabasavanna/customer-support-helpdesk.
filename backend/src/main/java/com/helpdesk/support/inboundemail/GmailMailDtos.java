package com.helpdesk.support.inboundemail;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

// Minimal Jackson mappings for the Gmail API JSON shapes this app actually reads. Deliberately
// not a full Gmail SDK model - only the fields used by GmailInboundEmailService/GmailEmailService.
// ignoreUnknown = true everywhere since Gmail responses carry many fields (labelIds, snippet,
// historyId, sizeEstimate, etc.) that are irrelevant here.

@JsonIgnoreProperties(ignoreUnknown = true)
record GmailMessageListResponse(List<GmailMessageListEntry> messages) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GmailMessageListEntry(String id, String threadId) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GmailMessage(String id, String threadId, String internalDate, GmailMessagePart payload) {
}

// A MIME part - Gmail messages are a tree of these. A leaf part (no "parts" of its own) carries
// its content directly in body.data (small/inline) or, for attachments, only body.attachmentId
// (requiring a separate fetch). A container part (multipart/*) has no body content, only "parts".
@JsonIgnoreProperties(ignoreUnknown = true)
record GmailMessagePart(
        String mimeType,
        String filename,
        List<GmailMessageHeader> headers,
        GmailMessagePartBody body,
        List<GmailMessagePart> parts) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GmailMessageHeader(String name, String value) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GmailMessagePartBody(String attachmentId, Long size, String data) {
}

// Response shape of GET .../messages/{messageId}/attachments/{attachmentId} - same fields as an
// inline part body, kept as a separate type for clarity at the call site.
@JsonIgnoreProperties(ignoreUnknown = true)
record GmailAttachmentContent(Long size, String data) {
}
