package com.pipeline.posespeechjoin.model;

import com.pipeline.pose.proto.AvatarPoseFrame;

public record PendingPoseFrame(
        long sessionId,
        String roomName,
        long timestamp,
        long tick,
        AvatarPoseFrame frame,
        long dueAtMillis) {
}
