package com.pipeline.posespeechjoin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pipeline.pose.proto.AvatarPoseBatch;
import com.pipeline.pose.proto.AvatarPoseFrame;
import com.pipeline.pose.proto.JointPose;
import com.pipeline.pose.proto.Quat;
import com.pipeline.pose.proto.Vec3;
import com.pipeline.posespeechjoin.model.EnrichedPoseRecord;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class PoseSpeechJoinEngineTest {

    private final PoseSpeechJoinEngine engine = new PoseSpeechJoinEngine(new ObjectMapper(), 50, 16);

    @Test
    void usesLatestSpeechAtOrBeforePoseTick() {
        engine.onSpeech("""
                {"sessionId":112234,"clientId":0,"tick":9,"eventType":"SpeechEnded","state":"Silent","valueSec":0.128}
                """.getBytes(StandardCharsets.UTF_8));
        engine.onSpeech("""
                {"sessionId":112234,"clientId":0,"tick":11,"eventType":"SpeechStarted","state":"InSpeech","valueSec":0.0}
                """.getBytes(StandardCharsets.UTF_8));

        engine.onPose(posePayload(112234L, 10L, 0L));

        List<EnrichedPoseRecord> records = engine.drainReady(System.currentTimeMillis() + 100);
        assertEquals(1, records.size());
        assertTrue(records.get(0).speech().matched());
        assertEquals(9L, records.get(0).speech().tick());
        assertEquals("SpeechEnded", records.get(0).speech().eventType());
        assertEquals("Silent", records.get(0).speech().state());
    }

    @Test
    void leavesSpeechUnmatchedWhenNoPriorSpeechExists() {
        engine.onSpeech("""
                {"sessionId":112234,"clientId":1,"tick":15,"eventType":"SpeechStarted","state":"InSpeech","valueSec":0.0}
                """.getBytes(StandardCharsets.UTF_8));

        engine.onPose(posePayload(112234L, 10L, 1L));

        List<EnrichedPoseRecord> records = engine.drainReady(System.currentTimeMillis() + 100);
        assertEquals(1, records.size());
        assertFalse(records.get(0).speech().matched());
    }

    private static byte[] posePayload(long sessionId, long tick, long clientId) {
        AvatarPoseFrame frame = AvatarPoseFrame.newBuilder()
                .setClientId(clientId)
                .addJoints(JointPose.newBuilder()
                        .setPos(Vec3.newBuilder().setX(1.0f).setY(2.0f).setZ(3.0f))
                        .setRot(Quat.newBuilder().setX(0.0f).setY(0.1f).setZ(0.2f).setW(1.0f)))
                .build();

        return AvatarPoseBatch.newBuilder()
                .setSessionId(sessionId)
                .setTimestamp(123456789L)
                .setTick(tick)
                .addFrames(frame)
                .build()
                .toByteArray();
    }
}
