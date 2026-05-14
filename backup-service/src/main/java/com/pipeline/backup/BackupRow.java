package com.pipeline.backup;

import java.time.LocalDateTime;

public record BackupRow(
        long sessionId,
        String roomName,
        long clientId,
        long tick,
        long timestamp,
        LocalDateTime timestampReadable,
        JointValue head,
        JointValue hlocal,
        JointValue hips,
        JointValue lclav,
        JointValue rclav,
        JointValue lwrist,
        JointValue rwrist,
        Long speechTick,
        Boolean speechState) {

    public record JointValue(
            Double x,
            Double y,
            Double z,
            Double rx,
            Double ry,
            Double rz,
            Double rw) {
    }
}
