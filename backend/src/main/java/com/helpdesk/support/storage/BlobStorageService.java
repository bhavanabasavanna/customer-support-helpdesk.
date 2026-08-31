package com.helpdesk.support.storage;

/**
 * Storage abstraction so the rest of the application never touches the Azure SDK directly.
 * Swapping authentication (connection string vs. Managed Identity) or even the storage
 * backend entirely only requires a new implementation of this interface.
 */
public interface BlobStorageService {

    void upload(String blobName, String contentType, byte[] content);

    BlobContent download(String blobName);

    void delete(String blobName);
}
