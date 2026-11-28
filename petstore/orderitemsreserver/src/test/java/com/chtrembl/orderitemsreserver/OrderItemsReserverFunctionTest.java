package com.chtrembl.orderitemsreserver;

import com.chtrembl.orderitemsreserver.service.BlobStorageService;
import com.microsoft.azure.functions.ExecutionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderItemsReserverFunctionTest {

    private BlobStorageService blobStorageService;
    private ExecutionContext context;
    private OrderItemsReserverFunction function;

    @BeforeEach
    void setUp() {
        blobStorageService = mock(BlobStorageService.class);
        context = mock(ExecutionContext.class);
        when(context.getLogger()).thenReturn(Logger.getLogger(OrderItemsReserverFunctionTest.class.getName()));
        function = new OrderItemsReserverFunction(blobStorageService);
    }

    @Test
    void run_validMessage_delegatesToBlobStorageService() throws Exception {
        String json = "{\"sessionId\":\"sess-123\",\"orderId\":\"ord-1\",\"email\":\"user@example.com\",\"status\":\"placed\",\"complete\":false}";
        when(blobStorageService.uploadOrderRequest(eq("sess-123"), any(OrderRequest.class), any(Logger.class)))
                .thenReturn("https://storage.blob.core.windows.net/order-items/order-sess-123.json");

        function.run(json, context);

        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(blobStorageService).uploadOrderRequest(eq("sess-123"), captor.capture(), any(Logger.class));
        assertEquals("sess-123", captor.getValue().getSessionId());
        assertEquals("ord-1", captor.getValue().getOrderId());
    }

    @Test
    void run_malformedJson_throwsRuntimeException() {
        assertThrows(RuntimeException.class, () -> function.run("{not-valid-json", context));
        verifyNoInteractions(blobStorageService);
    }

    @Test
    void run_missingSessionId_throwsRuntimeException() {
        String json = "{\"orderId\":\"ord-1\",\"status\":\"placed\"}";
        assertThrows(RuntimeException.class, () -> function.run(json, context));
        verifyNoInteractions(blobStorageService);
    }

    @Test
    void run_uploadFailsAfterRetries_rethrowsRuntimeException() throws Exception {
        String json = "{\"sessionId\":\"sess-fail\",\"orderId\":\"ord-2\"}";
        when(blobStorageService.uploadOrderRequest(eq("sess-fail"), any(OrderRequest.class), any(Logger.class)))
                .thenThrow(new RuntimeException("storage unavailable"));

        assertThrows(RuntimeException.class, () -> function.run(json, context));
    }
}
