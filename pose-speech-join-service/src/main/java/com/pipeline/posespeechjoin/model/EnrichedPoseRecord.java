package com.pipeline.posespeechjoin.model;

import java.util.List;

public record EnrichedPoseRecord(
        long sessionId,
        String roomName,
        long clientId,
        long timestamp,
        long tick,
        PosePayload pose,
        SpeechPayload speech) {

    public record PosePayload(List<JointPosePayload> joints, JointPosePayload headLocal) {}

    public record JointPosePayload(Vec3Payload pos, QuatPayload rot) {}

    public record Vec3Payload(float x, float y, float z) {}

    public record QuatPayload(float x, float y, float z, float w) {}

    public record SpeechPayload(
            boolean matched,
            Long tick,
            String eventType,
            String state,
            Double valueSec,
            Double probability,
            String objectName,
            Long objectId) {}
}
