package com.helpdesk.support.inboundemail;

public record InboundAttachment(
        String fileName,
        String contentType,
        long sizeBytes,
        byte[] contentBytes
) {
}
