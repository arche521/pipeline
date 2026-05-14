package com.pipeline.posespeechjoin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pipeline.posespeechjoin.model.EnrichedPoseRecord;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class JoinTopicProducer {

    private static final Logger log = LoggerFactory.getLogger(JoinTopicProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;
    private final long logSampleTicks;
    private final AtomicLong publishedCount = new AtomicLong();

    public JoinTopicProducer(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.poseSpeechJoin.output-topic}") String topic,
            @Value("${app.poseSpeechJoin.log-sample-ticks:30}") long logSampleTicks) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
        this.logSampleTicks = Math.max(1L, logSampleTicks);
    }

    public void publish(EnrichedPoseRecord record) {
        String key = record.sessionId() + ":" + record.clientId();

        try {
            String payload = objectMapper.writeValueAsString(record);
            kafkaTemplate.send(topic, key, payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish joined pose record. key={}, tick={}",
                                    key, record.tick(), ex);
                            return;
                        }

                        long count = publishedCount.incrementAndGet();
                        if (record.tick() % logSampleTicks == 0) {
                            var metadata = result.getRecordMetadata();
                            log.info(
                                    "Joined pose record published. count={}, topic={}, partition={}, offset={}, sessionId={}, roomName={}, clientId={}, tick={}, speechMatched={}, speechTick={}, bytes={}",
                                    count,
                                    metadata.topic(),
                                    metadata.partition(),
                                    metadata.offset(),
                                    record.sessionId(),
                                    record.roomName(),
                                    record.clientId(),
                                    record.tick(),
                                    record.speech().matched(),
                                    record.speech().tick(),
                                    payload.length());
                        }
                    });
        } catch (JsonProcessingException ex) {
            log.error("Failed to serialize joined pose record. key={}, tick={}", key, record.tick(), ex);
        }
    }
}
