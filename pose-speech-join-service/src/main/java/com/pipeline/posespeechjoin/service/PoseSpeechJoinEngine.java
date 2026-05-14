package com.pipeline.posespeechjoin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.protobuf.InvalidProtocolBufferException;
import com.pipeline.pose.proto.AvatarPoseBatch;
import com.pipeline.pose.proto.AvatarPoseFrame;
import com.pipeline.pose.proto.JointPose;
import com.pipeline.posespeechjoin.model.EnrichedPoseRecord;
import com.pipeline.posespeechjoin.model.PendingPoseFrame;
import com.pipeline.posespeechjoin.model.PoseIdentity;
import com.pipeline.posespeechjoin.model.SpeechEvent;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class PoseSpeechJoinEngine {

    private static final Logger log = LoggerFactory.getLogger(PoseSpeechJoinEngine.class);

    private final ObjectMapper objectMapper;
    private final long holdbackMillis;
    private final int speechHistoryLimit;
    private final Deque<PendingPoseFrame> pendingFrames = new ArrayDeque<>();
    private final Map<PoseIdentity, NavigableMap<Long, SpeechEvent>> speechStateByIdentity = new ConcurrentHashMap<>();

    public PoseSpeechJoinEngine(
            ObjectMapper objectMapper,
            @Value("${app.poseSpeechJoin.holdback-ms}") long holdbackMillis,
            @Value("${app.poseSpeechJoin.speech-history-limit}") int speechHistoryLimit) {
        this.objectMapper = objectMapper;
        this.holdbackMillis = holdbackMillis;
        this.speechHistoryLimit = speechHistoryLimit;
    }

    public synchronized void onSpeech(byte[] payload) {
        try {
            JsonNode root = objectMapper.readTree(payload);
            Long sessionId = longValue(root, "sessionId");
            Long clientId = longValue(root, "clientId");
            Long tick = longValue(root, "tick");

            if (sessionId == null || clientId == null || tick == null) {
                log.warn("Skipping speech event with missing key fields. payload={}", new String(payload));
                return;
            }

            SpeechEvent event = new SpeechEvent(
                    sessionId,
                    clientId,
                    tick,
                    textValue(root, "eventType"),
                    textValue(root, "state"),
                    doubleValue(root, "valueSec"),
                    doubleValue(root, "probability"),
                    textValue(root, "objectName"),
                    longValue(root, "objectId"));

            PoseIdentity identity = new PoseIdentity(sessionId, clientId);
            NavigableMap<Long, SpeechEvent> timeline =
                    speechStateByIdentity.computeIfAbsent(identity, ignored -> new TreeMap<>());
            timeline.put(tick, event);

            while (timeline.size() > speechHistoryLimit) {
                timeline.pollFirstEntry();
            }
        } catch (IOException ex) {
            log.warn("Skipping invalid speech payload. bytes={}", payload.length, ex);
        }
    }

    public synchronized void onPose(byte[] payload) {
        try {
            AvatarPoseBatch batch = AvatarPoseBatch.parseFrom(payload);
            long dueAt = System.currentTimeMillis() + holdbackMillis;

            batch.getFramesList().stream()
                    .sorted(Comparator.comparingLong(AvatarPoseFrame::getClientId))
                    .forEach(frame -> pendingFrames.addLast(new PendingPoseFrame(
                            batch.getSessionId(),
                            batch.getRoomName(),
                            batch.getTimestamp(),
                            batch.getTick(),
                            frame,
                            dueAt)));
        } catch (InvalidProtocolBufferException ex) {
            log.warn("Skipping invalid pose payload. bytes={}", payload.length, ex);
        }
    }

    public synchronized List<EnrichedPoseRecord> drainReady(long nowMillis) {
        List<EnrichedPoseRecord> ready = new ArrayList<>();

        while (!pendingFrames.isEmpty() && pendingFrames.peekFirst().dueAtMillis() <= nowMillis) {
            PendingPoseFrame pending = pendingFrames.removeFirst();
            ready.add(toEnrichedRecord(pending));
        }

        return ready;
    }

    private EnrichedPoseRecord toEnrichedRecord(PendingPoseFrame pending) {
        PoseIdentity identity = new PoseIdentity(pending.sessionId(), pending.frame().getClientId());
        NavigableMap<Long, SpeechEvent> timeline = speechStateByIdentity.get(identity);
        SpeechEvent matched = timeline == null ? null : floorEvent(timeline, pending.tick());

        return new EnrichedPoseRecord(
                pending.sessionId(),
                pending.roomName(),
                pending.frame().getClientId(),
                pending.timestamp(),
                pending.tick(),
                toPosePayload(pending.frame()),
                toSpeechPayload(matched));
    }

    private static SpeechEvent floorEvent(NavigableMap<Long, SpeechEvent> timeline, long tick) {
        Map.Entry<Long, SpeechEvent> entry = timeline.floorEntry(tick);
        return entry == null ? null : entry.getValue();
    }

    private static EnrichedPoseRecord.PosePayload toPosePayload(AvatarPoseFrame frame) {
        List<EnrichedPoseRecord.JointPosePayload> joints = frame.getJointsList().stream()
                .map(PoseSpeechJoinEngine::toJointPosePayload)
                .toList();
        EnrichedPoseRecord.JointPosePayload headLocal =
                frame.hasHeadLocal() ? toJointPosePayload(frame.getHeadLocal()) : null;
        return new EnrichedPoseRecord.PosePayload(joints, headLocal);
    }

    private static EnrichedPoseRecord.JointPosePayload toJointPosePayload(JointPose pose) {
        EnrichedPoseRecord.Vec3Payload pos = new EnrichedPoseRecord.Vec3Payload(
                pose.getPos().getX(),
                pose.getPos().getY(),
                pose.getPos().getZ());
        EnrichedPoseRecord.QuatPayload rot = new EnrichedPoseRecord.QuatPayload(
                pose.getRot().getX(),
                pose.getRot().getY(),
                pose.getRot().getZ(),
                pose.getRot().getW());
        return new EnrichedPoseRecord.JointPosePayload(pos, rot);
    }

    private static EnrichedPoseRecord.SpeechPayload toSpeechPayload(SpeechEvent event) {
        if (event == null) {
            return new EnrichedPoseRecord.SpeechPayload(false, null, null, null, null, null, null, null);
        }

        return new EnrichedPoseRecord.SpeechPayload(
                true,
                event.tick(),
                event.eventType(),
                event.state(),
                event.valueSec(),
                event.probability(),
                event.objectName(),
                event.objectId());
    }

    private static String textValue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static Long longValue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asLong();
    }

    private static Double doubleValue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asDouble();
    }
}
