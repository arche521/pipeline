package com.pipeline.backup;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

@Component
public class JoinRecordMapper {

    private static final int HIPS_INDEX = 1;
    private static final int HEAD_INDEX = 6;
    private static final int LEFT_CLAVICLE_INDEX = 7;
    private static final int RIGHT_CLAVICLE_INDEX = 12;
    private static final int LEFT_WRIST_INDEX = 18;
    private static final int RIGHT_WRIST_INDEX = 44;

    private final ObjectMapper objectMapper;
    private final ZoneId timestampZone;

    public JoinRecordMapper(ObjectMapper objectMapper, BackupProperties properties) {
        this.objectMapper = objectMapper;
        this.timestampZone = ZoneId.of(properties.getTimestampZone());
    }

    public BackupRow toRow(String payload) throws IOException {
        JsonNode root = objectMapper.readTree(payload);
        if (!root.isObject()) {
            throw new IllegalArgumentException("join message must be a JSON object");
        }

        long timestamp = requiredLong(root, "timestamp");
        JsonNode pose = root.path("pose");
        JsonNode joints = pose.path("joints");
        JsonNode speech = root.path("speech");

        return new BackupRow(
                requiredLong(root, "sessionId"),
                nullableText(root.get("roomName")),
                requiredLong(root, "clientId"),
                requiredLong(root, "tick"),
                timestamp,
                LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), timestampZone),
                jointAt(joints, HEAD_INDEX),
                jointValue(pose.path("headLocal")),
                jointAt(joints, HIPS_INDEX),
                jointAt(joints, LEFT_CLAVICLE_INDEX),
                jointAt(joints, RIGHT_CLAVICLE_INDEX),
                jointAt(joints, LEFT_WRIST_INDEX),
                jointAt(joints, RIGHT_WRIST_INDEX),
                nullableLong(speech.path("tick")),
                mappedSpeechState(speech.path("state")));
    }

    private long requiredLong(JsonNode root, String fieldName) {
        JsonNode value = root.get(fieldName);
        if (value == null || value.isNull() || value.isBoolean()) {
            throw new IllegalArgumentException("missing or invalid field: " + fieldName);
        }
        if (value.isIntegralNumber()) {
            return value.longValue();
        }
        if (value.isTextual()) {
            return Long.parseLong(value.asText());
        }

        throw new IllegalArgumentException("missing or invalid field: " + fieldName);
    }

    private BackupRow.JointValue jointAt(JsonNode joints, int index) {
        if (!joints.isArray() || index < 0 || index >= joints.size()) {
            return emptyJoint();
        }
        return jointValue(joints.get(index));
    }

    private BackupRow.JointValue jointValue(JsonNode joint) {
        if (joint == null || joint.isMissingNode() || joint.isNull()) {
            return emptyJoint();
        }

        JsonNode pos = joint.path("pos");
        JsonNode rot = joint.path("rot");
        return new BackupRow.JointValue(
                nullableDouble(pos.path("x")),
                nullableDouble(pos.path("y")),
                nullableDouble(pos.path("z")),
                nullableDouble(rot.path("x")),
                nullableDouble(rot.path("y")),
                nullableDouble(rot.path("z")),
                nullableDouble(rot.path("w")));
    }

    private BackupRow.JointValue emptyJoint() {
        return new BackupRow.JointValue(null, null, null, null, null, null, null);
    }

    private Double nullableDouble(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull() || value.isBoolean()) {
            return null;
        }
        if (value.isNumber()) {
            return value.doubleValue();
        }
        if (value.isTextual() && !value.asText().isBlank()) {
            return Double.parseDouble(value.asText());
        }
        return null;
    }

    private Long nullableLong(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull() || value.isBoolean()) {
            return null;
        }
        if (value.isIntegralNumber()) {
            return value.longValue();
        }
        if (value.isTextual() && !value.asText().isBlank()) {
            return Long.parseLong(value.asText());
        }
        return null;
    }

    private String nullableText(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) {
            return null;
        }
        return value.asText();
    }

    private Boolean mappedSpeechState(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (value.isBoolean()) {
            return value.booleanValue();
        }
        if (value.isIntegralNumber()) {
            int numeric = value.intValue();
            if (numeric == 0) {
                return false;
            }
            if (numeric == 1) {
                return true;
            }
            return null;
        }

        String state = nullableText(value);
        if (state == null || state.isBlank()) {
            return null;
        }
        if ("Silent".equalsIgnoreCase(state)) {
            return false;
        }
        if ("InSpeech".equalsIgnoreCase(state)) {
            return true;
        }
        if ("false".equalsIgnoreCase(state) || "0".equals(state)) {
            return false;
        }
        if ("true".equalsIgnoreCase(state) || "1".equals(state)) {
            return true;
        }
        return null;
    }
}
