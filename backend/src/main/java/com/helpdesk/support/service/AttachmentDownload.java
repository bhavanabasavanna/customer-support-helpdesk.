package com.helpdesk.support.service;

public record AttachmentDownload(String fileName, String contentType, byte[] data) {
}
