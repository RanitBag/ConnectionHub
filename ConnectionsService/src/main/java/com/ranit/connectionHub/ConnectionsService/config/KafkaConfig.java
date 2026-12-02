package com.ranit.connectionHub.ConnectionsService.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class KafkaConfig {

    public static final String CONNECTION_REQUEST_SENT_TOPIC = "connection_request_sent_topic";
    public static final String CONNECTION_REQUEST_ACCEPTED_TOPIC = "connection_request_accepted_topic";

    @Bean
    public NewTopic connectionRequestSentTopic() {
        return new NewTopic(CONNECTION_REQUEST_SENT_TOPIC, 3, (short) 1);
    }

    @Bean
    public NewTopic connectionRequestAcceptedTopic() {
        return new NewTopic(CONNECTION_REQUEST_ACCEPTED_TOPIC, 3, (short) 1);
    }
}
