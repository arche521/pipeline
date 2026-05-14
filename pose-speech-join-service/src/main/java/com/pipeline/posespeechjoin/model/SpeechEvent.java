package com.pipeline.posespeechjoin.model;

public record SpeechEvent(
        long sessionId,
        long clientId,
        long tick,
        String eventType,
        String state,
        Double valueSec,
        Double probability,
        String objectName,
        Long objectId) {
}
