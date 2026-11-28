package com.chtrembl.orderitemsreserver.service;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.common.policy.RequestRetryOptions;
import com.azure.storage.common.policy.RetryPolicyType;
import com.chtrembl.orderitemsreserver.OrderRequest;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;

public class BlobStorageService {

    public static final int DEFAULT_MAX_RETRIES = 3;
    public static final long DEFAULT_INITIAL_BACKOFF_MS = 1000L;

    private static final ObjectMapper objectMapper = new ObjectMapper();

    @FunctionalInterface
    public interface BackoffSleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private final String containerName;
    private final int maxRetries;
    private final long initialBackoffMs;
    private final BackoffSleeper sleeper;
    private final BlobContainerClient containerClient;

    public BlobStorageService(String connectionString, String containerName, Logger logger) {
        this(connectionString, containerName, DEFAULT_MAX_RETRIES, logger);
    }

    public BlobStorageService(String connectionString, String containerName, int maxRetries, Logger logger) {
        this.containerName = (containerName != null && !containerName.isBlank()) ? containerName : "order-items";
        this.maxRetries = Math.max(0, maxRetries);
        this.initialBackoffMs = DEFAULT_INITIAL_BACKOFF_MS;
        this.sleeper = Thread::sleep;
        this.containerClient = createContainerClient(connectionString, logger);
    }

    BlobStorageService(BlobContainerClient containerClient, int maxRetries, long initialBackoffMs, BackoffSleeper sleeper) {
        this.containerName = "order-items";
        this.maxRetries = Math.max(0, maxRetries);
        this.initialBackoffMs = initialBackoffMs;
        this.sleeper = sleeper;
        this.containerClient = containerClient;
    }

    private BlobContainerClient createContainerClient(String connectionString, Logger logger) {
        logger.info("Initializing BlobStorageService with container: " + this.containerName
                + ", maxRetries: " + this.maxRetries);

        if (connectionString == null || connectionString.isBlank()) {
            logger.warning("AZURE_STORAGE_CONNECTION_STRING is not configured — blob storage will be unavailable.");
            return null;
        }

        try {
            RequestRetryOptions singleTryOptions = new RequestRetryOptions(
                    RetryPolicyType.FIXED, 1, (Integer) null, null, null, null);
            BlobServiceClient blobServiceClient = new BlobServiceClientBuilder()
                    .connectionString(connectionString)
                    .retryOptions(singleTryOptions)
                    .buildClient();

            return blobServiceClient.getBlobContainerClient(this.containerName);
        } catch (Exception e) {
            logger.severe("Failed to build blob storage client for container '"
                    + this.containerName + "': " + e.getMessage());
            return null;
        }
    }

    public String uploadOrderRequest(String sessionId, OrderRequest orderRequest, Logger logger) throws Exception {
        if (containerClient == null) {
            throw new IllegalStateException(
                    "Blob storage client is not initialized. Verify AZURE_STORAGE_CONNECTION_STRING is set.");
        }

        String blobName = String.format("order-%s.json", sessionId);
        String jsonContent = objectMapper.writeValueAsString(orderRequest);
        byte[] jsonBytes = jsonContent.getBytes(StandardCharsets.UTF_8);

        int totalAttempts = 1 + maxRetries;
        Exception lastException = null;

        for (int attempt = 1; attempt <= totalAttempts; attempt++) {
            try {
                containerClient.createIfNotExists();
                BlobClient blobClient = containerClient.getBlobClient(blobName);
                try (ByteArrayInputStream inputStream = new ByteArrayInputStream(jsonBytes)) {
                    blobClient.upload(inputStream, jsonBytes.length, true);
                }
                logger.info("Uploaded order blob '" + blobName + "' for session: " + sessionId
                        + " on attempt " + attempt + " of " + totalAttempts);
                return blobClient.getBlobUrl();
            } catch (Exception e) {
                lastException = e;
                logger.warning("Blob upload attempt " + attempt + " of " + totalAttempts
                        + " failed for session '" + sessionId + "': " + e.getMessage());

                if (attempt < totalAttempts) {
                    long backoffMs = initialBackoffMs * (1L << (attempt - 1));
                    try {
                        sleeper.sleep(backoffMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Interrupted during blob upload retry backoff", ie);
                    }
                }
            }
        }

        logger.severe("Blob upload failed after " + totalAttempts + " attempts for session '" + sessionId + "'");
        throw lastException;
    }
}
