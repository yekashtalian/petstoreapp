package com.chtrembl.petstoreapp.service;

import com.azure.messaging.servicebus.ServiceBusMessage;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import com.chtrembl.petstoreapp.model.dto.OrderItemsRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderReservationPublisher {

    private final Optional<ServiceBusSenderClient> senderClient;
    private final ObjectMapper objectMapper;

    public void publish(OrderItemsRequest orderItemsRequest) {
        if (senderClient.isEmpty()) {
            log.warn("Service Bus sender client is not configured; skipping order reservation publish for session: {}",
                    orderItemsRequest.getSessionId());
            return;
        }

        try {
            String payload = objectMapper.writeValueAsString(orderItemsRequest);
            ServiceBusMessage message = new ServiceBusMessage(payload);
            message.setContentType("application/json");

            if (orderItemsRequest.getSessionId() != null) {
                message.getApplicationProperties().put("sessionId", orderItemsRequest.getSessionId());
            }
            if (orderItemsRequest.getOrderId() != null) {
                message.getApplicationProperties().put("orderId", orderItemsRequest.getOrderId());
            }
            if (orderItemsRequest.getEmail() != null) {
                message.getApplicationProperties().put("email", orderItemsRequest.getEmail());
            }

            senderClient.get().sendMessage(message);
            log.info("Published order reservation to Service Bus for session: {}", orderItemsRequest.getSessionId());
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to publish order reservation for session: " + orderItemsRequest.getSessionId(), e);
        }
    }
}
