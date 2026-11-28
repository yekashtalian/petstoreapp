package com.chtrembl.petstoreapp.config;

import com.azure.messaging.servicebus.ServiceBusClientBuilder;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnExpression("!'${petstore.messaging.servicebus.connection-string:}'.isEmpty()")
@Slf4j
public class ServiceBusConfig {

	@Bean(destroyMethod = "close")
	public ServiceBusSenderClient orderItemsSenderClient(
			@Value("${petstore.messaging.servicebus.connection-string}") String connectionString,
			@Value("${petstore.messaging.servicebus.queue-name}") String queueName) {

		log.info("Configuring Service Bus sender for queue: {}", queueName);

		return new ServiceBusClientBuilder()
				.connectionString(connectionString)
				.sender()
				.queueName(queueName)
				.buildClient();
	}
}