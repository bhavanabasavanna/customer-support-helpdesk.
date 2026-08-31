package com.helpdesk.support.inboundemail;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

// Minimal Jackson mappings for the Graph mail JSON shapes this app actually reads. Deliberately
// not a full Graph SDK model - only the fields used by MicrosoftGraphInboundEmailService.
// ignoreUnknown = true everywhere since Graph responses carry many fields (@odata.context, etc.)
// that are irrelevant here.

@JsonIgnoreProperties(ignoreUnknown = true)
record GraphMessageListResponse(List<GraphMessage> value) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GraphMessage(
        String id,
        String internetMessageId,
        String conversationId,
        String subject,
        String receivedDateTime,
        GraphEmailAddressWrapper from,
        GraphBody body,
        boolean hasAttachments) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GraphEmailAddressWrapper(GraphEmailAddress emailAddress) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GraphEmailAddress(String name, String address) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GraphBody(String contentType, String content) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GraphAttachmentListResponse(List<GraphAttachmentMeta> value) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GraphAttachmentMeta(
        String id,
        String name,
        String contentType,
        Long size,
        @JsonProperty("@odata.type") String odataType) {
}

@JsonIgnoreProperties(ignoreUnknown = true)
record GraphFileAttachment(
        String id,
        String name,
        String contentType,
        Long size,
        String contentBytes,
        @JsonProperty("@odata.type") String odataType) {
}
