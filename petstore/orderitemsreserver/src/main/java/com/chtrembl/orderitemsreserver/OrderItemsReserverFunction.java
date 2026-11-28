package com.chtrembl.orderitemsreserver;

import com.chtrembl.orderitemsreserver.service.BlobStorageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.azure.functions.ExecutionContext;
import com.microsoft.azure.functions.annotation.FunctionName;
import com.microsoft.azure.functions.annotation.ServiceBusQueueTrigger;

import java.util.logging.Logger;

public class OrderItemsReserverFunction {

    private static volatile BlobStorageService sharedBlobStorageService;
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private final BlobStorageService injectedBlobStorageService;

    public OrderItemsReserverFunction() {
        this.injectedBlobStorageService = null;
    }

    OrderItemsReserverFunction(BlobStorageService blobStorageService) {
        this.injectedBlobStorageService = blobStorageService;
    }

    private BlobStorageService getBlobStorageService(ExecutionContext context) {
        if (injectedBlobStorageService != null) {
            return injectedBlobStorageService;
        }
        if (sharedBlobStorageService == null) {
            synchronized (OrderItemsReserverFunction.class) {
                if (sharedBlobStorageService == null) {
                    String connectionString = System.getenv("AZURE_STORAGE_CONNECTION_STRING");
                    String containerName = System.getenv("AZURE_STORAGE_CONTAINER_NAME");
                    if (containerName == null || containerName.isEmpty()) {
                        containerName = "order-items";
                    }
                    int maxRetries = parseMaxRetries(System.getenv("BLOB_UPLOAD_MAX_RETRIES"), context.getLogger());
                    sharedBlobStorageService = new BlobStorageService(
                            connectionString, containerName, maxRetries, context.getLogger());
                }
            }
        }
        return sharedBlobStorageService;
    }

    private static int parseMaxRetries(String value, Logger logger) {
        if (value == null || value.isBlank()) {
            return BlobStorageService.DEFAULT_MAX_RETRIES;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return Math.max(0, parsed);
        } catch (NumberFormatException e) {
            logger.warning("Invalid BLOB_UPLOAD_MAX_RETRIES value '" + value + "', using default "
                    + BlobStorageService.DEFAULT_MAX_RETRIES);
            return BlobStorageService.DEFAULT_MAX_RETRIES;
        }
    }

    @FunctionName("reserve-order-items")
    public void run(
            @ServiceBusQueueTrigger(
                    name = "message",
                    queueName = "%SERVICE_BUS_QUEUE_NAME%",
                    connection = "SERVICE_BUS_CONNECTION"
            ) String message,
            final ExecutionContext context) {

        Logger logger = context.getLogger();
        logger.info("OrderItemsReserver triggered by Service Bus message");

        if (message == null || message.isBlank()) {
            logger.severe("Received empty Service Bus message; dead-lettering.");
            throw new RuntimeException("Service Bus message body is empty");
        }

        OrderRequest orderRequest;
        try {
            orderRequest = objectMapper.readValue(message, OrderRequest.class);
        } catch (Exception e) {
            logger.severe("Failed to deserialize OrderRequest JSON: " + e.getMessage());
            throw new RuntimeException("Invalid OrderRequest JSON payload", e);
        }

        if (orderRequest.getSessionId() == null || orderRequest.getSessionId().isBlank()) {
            logger.severe("Missing or blank sessionId in OrderRequest; dead-lettering.");
            throw new RuntimeException("sessionId is required in OrderRequest");
        }

        try {
            logger.info("Processing reservation for sessionId=" + orderRequest.getSessionId());
            String blobUrl = getBlobStorageService(context)
                    .uploadOrderRequest(orderRequest.getSessionId(), orderRequest, logger);
            logger.info("Reservation complete for sessionId=" + orderRequest.getSessionId()
                    + " | blobUrl=" + blobUrl);
        } catch (Exception e) {
            logger.severe("Failed to reserve order items for sessionId=" + orderRequest.getSessionId()
                    + " after retries: " + e.getMessage());
            throw new RuntimeException(
                    "Failed to upload order items for sessionId=" + orderRequest.getSessionId(), e);
        }
    }
}
