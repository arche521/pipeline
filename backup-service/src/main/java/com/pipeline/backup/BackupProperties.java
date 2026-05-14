package com.pipeline.backup;

import java.time.ZoneId;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.backup")
public class BackupProperties {

    private static final Pattern TABLE_NAME_PATTERN =
            Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");

    private String topic = "pose-speech-join-topic";
    private String groupId = "backup-service";
    private String tableName = "pose_speech_join_backup";
    private String timestampZone = "Asia/Seoul";
    private int batchSize = 100;
    private int maxPollRecords = 100;
    private int maxPollIntervalMs = 600000;
    private long flushIntervalMs = 5000;
    private long pollTimeoutMs = 500;
    private long flushRetryBackoffMs = 2000;
    private String autoOffsetReset = "earliest";

    public void validate() {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("app.backup.topic must not be blank");
        }
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("app.backup.group-id must not be blank");
        }
        if (tableName == null || !TABLE_NAME_PATTERN.matcher(tableName).matches()) {
            throw new IllegalArgumentException(
                    "app.backup.table-name must be a simple table name or schema.table");
        }
        if (timestampZone == null || timestampZone.isBlank()) {
            throw new IllegalArgumentException("app.backup.timestamp-zone must not be blank");
        }
        ZoneId.of(timestampZone);
        if (batchSize <= 0) {
            throw new IllegalArgumentException("app.backup.batch-size must be greater than 0");
        }
        if (maxPollRecords <= 0) {
            throw new IllegalArgumentException("app.backup.max-poll-records must be greater than 0");
        }
        if (maxPollIntervalMs <= 0) {
            throw new IllegalArgumentException("app.backup.max-poll-interval-ms must be greater than 0");
        }
        if (flushIntervalMs <= 0) {
            throw new IllegalArgumentException("app.backup.flush-interval-ms must be greater than 0");
        }
        if (pollTimeoutMs <= 0) {
            throw new IllegalArgumentException("app.backup.poll-timeout-ms must be greater than 0");
        }
        if (flushRetryBackoffMs < 0) {
            throw new IllegalArgumentException(
                    "app.backup.flush-retry-backoff-ms must be zero or greater");
        }
        if (!"earliest".equals(autoOffsetReset) && !"latest".equals(autoOffsetReset)
                && !"none".equals(autoOffsetReset)) {
            throw new IllegalArgumentException(
                    "app.backup.auto-offset-reset must be earliest, latest, or none");
        }
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getGroupId() {
        return groupId;
    }

    public void setGroupId(String groupId) {
        this.groupId = groupId;
    }

    public String getTableName() {
        return tableName;
    }

    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    public String getTimestampZone() {
        return timestampZone;
    }

    public void setTimestampZone(String timestampZone) {
        this.timestampZone = timestampZone;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public int getMaxPollRecords() {
        return maxPollRecords;
    }

    public void setMaxPollRecords(int maxPollRecords) {
        this.maxPollRecords = maxPollRecords;
    }

    public int getMaxPollIntervalMs() {
        return maxPollIntervalMs;
    }

    public void setMaxPollIntervalMs(int maxPollIntervalMs) {
        this.maxPollIntervalMs = maxPollIntervalMs;
    }

    public long getFlushIntervalMs() {
        return flushIntervalMs;
    }

    public void setFlushIntervalMs(long flushIntervalMs) {
        this.flushIntervalMs = flushIntervalMs;
    }

    public long getPollTimeoutMs() {
        return pollTimeoutMs;
    }

    public void setPollTimeoutMs(long pollTimeoutMs) {
        this.pollTimeoutMs = pollTimeoutMs;
    }

    public long getFlushRetryBackoffMs() {
        return flushRetryBackoffMs;
    }

    public void setFlushRetryBackoffMs(long flushRetryBackoffMs) {
        this.flushRetryBackoffMs = flushRetryBackoffMs;
    }

    public String getAutoOffsetReset() {
        return autoOffsetReset;
    }

    public void setAutoOffsetReset(String autoOffsetReset) {
        this.autoOffsetReset = autoOffsetReset;
    }
}
