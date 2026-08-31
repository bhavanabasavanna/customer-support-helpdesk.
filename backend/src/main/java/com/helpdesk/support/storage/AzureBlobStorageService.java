package com.helpdesk.support.storage;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobErrorCode;
import com.azure.storage.blob.models.BlobHttpHeaders;
import com.azure.storage.blob.models.BlobStorageException;
import com.helpdesk.support.config.AzureStorageProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/**
 * The only class in the application that knows about the Azure SDK. Everything else
 * depends on {@link BlobStorageService}, so authentication can move from a connection
 * string to Managed Identity (DefaultAzureCredential + account URL, no secret at all)
 * by changing {@link #buildClient()} alone.
 */
@Service
public class AzureBlobStorageService implements BlobStorageService {

    private static final Logger log = LoggerFactory.getLogger(AzureBlobStorageService.class);

    private final AzureStorageProperties properties;
    private BlobContainerClient containerClient;

    public AzureBlobStorageService(AzureStorageProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void init() {
        if (!properties.isConfigured()) {
            log.warn("AZURE_STORAGE_CONNECTION_STRING is not set - attachment upload/download/delete "
                    + "will fail until it is configured. The rest of the application is unaffected.");
            return;
        }
        BlobServiceClient serviceClient = buildClient();
        this.containerClient = serviceClient.getBlobContainerClient(properties.getContainerName());
        // Always created without a public access type, i.e. private. Never pass a
        // PublicAccessType here - that is exactly the anonymous-access door this must stay closed.
        this.containerClient.createIfNotExists();
    }

    private BlobServiceClient buildClient() {
        // Local/dev today: connection string (a secret, from AZURE_STORAGE_CONNECTION_STRING).
        // Real Azure deployment later: swap this one method to
        //   new BlobServiceClientBuilder().endpoint(accountUrl).credential(new DefaultAzureCredentialBuilder().build()).buildClient()
        // No other class in the app needs to change.
        return new BlobServiceClientBuilder()
                .connectionString(properties.getConnectionString())
                .buildClient();
    }

    private BlobContainerClient requireContainer() {
        if (containerClient == null) {
            throw new StorageException(
                    "Attachment storage is not configured. Set AZURE_STORAGE_CONNECTION_STRING to enable file uploads.");
        }
        return containerClient;
    }

    @Override
    public void upload(String blobName, String contentType, byte[] content) {
        BlobClient blobClient = requireContainer().getBlobClient(blobName);
        try {
            blobClient.upload(new ByteArrayInputStream(content), content.length, true);
            blobClient.setHttpHeaders(new BlobHttpHeaders().setContentType(contentType));
        } catch (BlobStorageException e) {
            throw new StorageException("Failed to upload file to storage", e);
        }
    }

    @Override
    public BlobContent download(String blobName) {
        BlobClient blobClient = requireContainer().getBlobClient(blobName);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            blobClient.downloadStream(output);
            String contentType = blobClient.getProperties().getContentType();
            return new BlobContent(output.toByteArray(), contentType);
        } catch (BlobStorageException e) {
            if (e.getErrorCode() == BlobErrorCode.BLOB_NOT_FOUND) {
                throw new BlobNotFoundException("The file for this attachment could not be found in storage");
            }
            throw new StorageException("Failed to download file from storage", e);
        }
    }

    @Override
    public void delete(String blobName) {
        BlobClient blobClient = requireContainer().getBlobClient(blobName);
        try {
            blobClient.deleteIfExists();
        } catch (BlobStorageException e) {
            throw new StorageException("Failed to delete file from storage", e);
        }
    }
}
