package com.chtrembl.orderitemsreserver.service;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.chtrembl.orderitemsreserver.OrderRequest;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BlobStorageServiceTest {

    private static final Logger LOGGER = Logger.getLogger(BlobStorageServiceTest.class.getName());

    private OrderRequest sampleRequest(String sessionId) {
        OrderRequest request = new OrderRequest();
        request.setSessionId(sessionId);
        request.setOrderId("order-1");
        request.setEmail("customer@example.com");
        request.setStatus("placed");
        return request;
    }

    @Test
    void uploadOrderRequest_succeedsOnFirstAttempt() throws Exception {
        BlobContainerClient containerClient = mock(BlobContainerClient.class);
        BlobClient blobClient = mock(BlobClient.class);
        when(containerClient.getBlobClient("order-sess-1.json")).thenReturn(blobClient);
        when(blobClient.getBlobUrl()).thenReturn("https://storage.blob.core.windows.net/order-items/order-sess-1.json");

        List<Long> sleeps = new ArrayList<>();
        BlobStorageService service = new BlobStorageService(containerClient, 3, 1000L, sleeps::add);

        String url = service.uploadOrderRequest("sess-1", sampleRequest("sess-1"), LOGGER);

        assertEquals("https://storage.blob.core.windows.net/order-items/order-sess-1.json", url);
        verify(blobClient, times(1)).upload(any(InputStream.class), anyLong(), eq(true));
        assertEquals(List.of(), sleeps);
    }

    @Test
    void uploadOrderRequest_failsTwiceThenSucceedsOnThirdAttempt() throws Exception {
        BlobContainerClient containerClient = mock(BlobContainerClient.class);
        BlobClient blobClient = mock(BlobClient.class);
        when(containerClient.getBlobClient("order-sess-2.json")).thenReturn(blobClient);
        when(blobClient.getBlobUrl()).thenReturn("https://storage.blob.core.windows.net/order-items/order-sess-2.json");

        doThrow(new RuntimeException("transient-1"))
                .doThrow(new RuntimeException("transient-2"))
                .doNothing()
                .when(blobClient).upload(any(InputStream.class), anyLong(), anyBoolean());

        List<Long> sleeps = new ArrayList<>();
        BlobStorageService service = new BlobStorageService(containerClient, 3, 1000L, sleeps::add);

        String url = service.uploadOrderRequest("sess-2", sampleRequest("sess-2"), LOGGER);

        assertEquals("https://storage.blob.core.windows.net/order-items/order-sess-2.json", url);
        verify(blobClient, times(3)).upload(any(InputStream.class), anyLong(), eq(true));
        assertEquals(List.of(1000L, 2000L), sleeps);
    }

    @Test
    void uploadOrderRequest_failsAllFourAttempts_throwsLastException() {
        BlobContainerClient containerClient = mock(BlobContainerClient.class);
        BlobClient blobClient = mock(BlobClient.class);
        when(containerClient.getBlobClient("order-sess-3.json")).thenReturn(blobClient);

        RuntimeException finalError = new RuntimeException("attempt-4-error");
        doThrow(new RuntimeException("attempt-1-error"))
                .doThrow(new RuntimeException("attempt-2-error"))
                .doThrow(new RuntimeException("attempt-3-error"))
                .doThrow(finalError)
                .when(blobClient).upload(any(InputStream.class), anyLong(), anyBoolean());

        List<Long> sleeps = new ArrayList<>();
        BlobStorageService service = new BlobStorageService(containerClient, 3, 1000L, sleeps::add);

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> service.uploadOrderRequest("sess-3", sampleRequest("sess-3"), LOGGER));

        assertEquals(finalError, thrown);
        verify(blobClient, times(4)).upload(any(InputStream.class), anyLong(), eq(true));
        assertEquals(List.of(1000L, 2000L, 4000L), sleeps);
    }
}
