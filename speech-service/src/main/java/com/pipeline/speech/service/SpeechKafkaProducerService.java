package com.pipeline.speech.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class SpeechKafkaProducerService {

    private static final Logger log = LoggerFactory.getLogger(SpeechKafkaProducerService.class);

    private final KafkaTemplate<String, byte[]> kafkaTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String topic;
    private final boolean logMessage;
    public SpeechKafkaProducerService(
            KafkaTemplate<String, byte[]> kafkaTemplate,
            @Value("${app.speech.topic}") String topic,
            @Value("${app.speech.log-message}") boolean logMessage) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.logMessage = logMessage;
    }

    public void publish(byte[] payload) {
        String key = null;

        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode clientId = root.get("clientId");
            if (clientId != null && !clientId.isNull()) {
                key = clientId.asText();
            }

            long tick = longValue(root, "tick");
            if (logMessage) {
                log.info(
                        "Speech event received. SessionId={}, tick={}, clientId={}, eventType={}, state={}, bytes={}",
                        textValue(root, "sessionId"),
                        tick,
                        textValue(root, "clientId"),
                        textValue(root, "eventType"),
                        textValue(root, "state"),
                        payload.length);
            }
        } catch (Exception ex) {
            log.warn("Invalid speech JSON received. bytes={}, payload={}",
                    payload.length, new String(payload, StandardCharsets.UTF_8), ex);
        }

        kafkaTemplate.send(topic, key, payload)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish speech event. bytes={}", payload.length, ex);
                    }
                });
    }

    private static String textValue(JsonNode root, String field) {
        JsonNode value = root.get(field);
        return value == null || value.isNull() ? "" : value.asText();
    }

    private static long longValue(JsonNode root, String field) {
        JsonNode value = root.get(field);
        return value == null || value.isNull() ? 0L : value.asLong(0L);
    }
}
