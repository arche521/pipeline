package com.pipeline.pose.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class KafkaProducerService {

    private static final Logger log = LoggerFactory.getLogger(KafkaProducerService.class);

    private final KafkaTemplate<String, byte[]> kafkaTemplate;
    private final String topic;

    public KafkaProducerService(
            KafkaTemplate<String, byte[]> kafkaTemplate,
            @Value("${app.pose.topic}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public void publish(String sessionId, byte[] payload) {
        kafkaTemplate.send(topic, sessionId, payload)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish pose batch. sessionId={}, bytes={}",
                                sessionId, payload.length, ex);
                        return;
                    }

                    if (result != null && log.isDebugEnabled()) {
                        log.debug("Published pose batch. topic={}, partition={}, offset={}, sessionId={}",
                                result.getRecordMetadata().topic(),
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset(),
                                sessionId);
                    }
                });
    }
}
