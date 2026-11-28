package com.chtrembl.petstoreapp.service;

import com.azure.messaging.servicebus.ServiceBusMessage;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import com.chtrembl.petstoreapp.model.Product;
import com.chtrembl.petstoreapp.model.dto.OrderItemsRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class OrderReservationPublisherTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void publish_sendsJsonMessageWithExpectedPropertiesAndWithoutSessionIdAsMessageId() throws Exception {
        ServiceBusSenderClient senderClient = mock(ServiceBusSenderClient.class);
        OrderReservationPublisher publisher = new OrderReservationPublisher(Optional.of(senderClient), objectMapper);

        Product product = new Product();
        product.setId(42L);
        product.setName("Ball");
        product.setQuantity(2);

        OrderItemsRequest request = new OrderItemsRequest(
                "session-abc",
                "order-abc",
                "buyer@example.com",
                List.of(product),
                "placed",
                false
        );

        publisher.publish(request);

        ArgumentCaptor<ServiceBusMessage> captor = ArgumentCaptor.forClass(ServiceBusMessage.class);
        verify(senderClient).sendMessage(captor.capture());

        ServiceBusMessage sent = captor.getValue();
        assertEquals("application/json", sent.getContentType());
        assertEquals("session-abc", sent.getApplicationProperties().get("sessionId"));
        assertEquals("order-abc", sent.getApplicationProperties().get("orderId"));
        assertEquals("buyer@example.com", sent.getApplicationProperties().get("email"));
        assertNotEquals("session-abc", sent.getMessageId());

        String body = sent.getBody().toString();
        assertTrue(body.contains("\"sessionId\":\"session-abc\""));
        assertTrue(body.contains("\"orderId\":\"order-abc\""));
        assertTrue(body.contains("\"name\":\"Ball\""));
    }

    @Test
    void publish_whenSenderAbsent_returnsCleanlyWithoutThrowing() {
        OrderReservationPublisher publisher = new OrderReservationPublisher(Optional.empty(), objectMapper);
        OrderItemsRequest request = new OrderItemsRequest();
        request.setSessionId("session-local");

        publisher.publish(request);
    }
}
