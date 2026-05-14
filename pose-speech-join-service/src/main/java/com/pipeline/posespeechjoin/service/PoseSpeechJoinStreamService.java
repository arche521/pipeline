package com.pipeline.posespeechjoin.service;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class PoseSpeechJoinStreamService {

    private final PoseSpeechJoinEngine engine;
    private final JoinTopicProducer producer;

    public PoseSpeechJoinStreamService(PoseSpeechJoinEngine engine, JoinTopicProducer producer) {
        this.engine = engine;
        this.producer = producer;
    }

    @KafkaListener(
            topics = "${app.poseSpeechJoin.pose-topic}",
            containerFactory = "byteArrayKafkaListenerContainerFactory")
    public void consumePose(byte[] payload) {
        engine.onPose(payload);
    }

    @KafkaListener(
            topics = "${app.poseSpeechJoin.speech-topic}",
            containerFactory = "byteArrayKafkaListenerContainerFactory")
    public void consumeSpeech(byte[] payload) {
        engine.onSpeech(payload);
    }

    @Scheduled(fixedDelayString = "${app.poseSpeechJoin.flush-interval-ms}")
    public void flushReady() {
        engine.drainReady(System.currentTimeMillis()).forEach(producer::publish);
    }
}
