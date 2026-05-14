package org.kisti.oxr.inference;

import jakarta.annotation.PreDestroy;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class DbInferService {

    private static final String TABLE_NAME = "public.pose_speech_join_backup";

    private final JdbcTemplate jdbcTemplate;
    private final RestTemplate rest = new RestTemplate();
    private final Map<String, HistoryJob> jobs = new ConcurrentHashMap<>();

    @Value("${infer.window-size:10}")
    private int windowSize;

    @Value("${infer.history.emit-delay-ms:40}")
    private long historyEmitDelayMs;

    @Value("${infer.web-server-url}")
    private String webServerUrl;

    public DbInferService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean startHistoryInfer(
            Long sessionId,
            String clientId,
            int maxJoints,
            String fromUtc,
            String toUtc
    ) {
        if (sessionId == null || clientId == null || clientId.isBlank()) {
            return false;
        }

        Long clientIdLong;
        try {
            clientIdLong = Long.parseLong(clientId);
        } catch (Exception e) {
            System.out.println("[INFER][DB] invalid clientId (must be number): " + clientId);
            return false;
        }

        Instant from = parseUtc(fromUtc);
        Instant to = parseUtc(toUtc);
        if (from == null || to == null || from.isAfter(to)) {
            return false;
        }

        String key = clientJobKey(sessionId, clientId);
        HistoryJob existing = jobs.remove(key);
        if (existing != null) {
            existing.running.set(false);
            postEventToWeb(sessionId, clientId, "status", "existing history infer job stopped before restart");
        }

        HistoryJob job = HistoryJob.forClient(sessionId, clientId, clientIdLong, maxJoints, from, to);
        HistoryJob prev = jobs.putIfAbsent(key, job);
        if (prev != null) {
            prev.running.set(false);
            jobs.remove(key, prev);
            postEventToWeb(sessionId, clientId, "status", "concurrent history infer job stopped before restart");
            prev = jobs.putIfAbsent(key, job);
            if (prev != null) {
                return false;
            }
        }

        Thread thread = new Thread(() -> dbLoop(job), "infer-db-" + sessionId + "-" + clientId);
        thread.setDaemon(true);
        job.thread = thread;
        thread.start();

        postEventToWeb(
                sessionId,
                clientId,
                "status",
                "db history infer started (fromUtc=" + from + ", toUtc=" + to + ")"
        );
        return true;
    }

    public boolean startHistoryInferByRoom(
            String roomName,
            int maxJoints,
            String fromUtc,
            String toUtc
    ) {
        String normalizedRoomName = normalizeText(roomName);
        if (normalizedRoomName == null) {
            return false;
        }

        Instant from = parseUtc(fromUtc);
        Instant to = parseUtc(toUtc);
        if (from == null || to == null || from.isAfter(to)) {
            return false;
        }

        String key = roomJobKey(normalizedRoomName);
        HistoryJob existing = jobs.remove(key);
        if (existing != null) {
            existing.running.set(false);
            postEventToWeb(null, null, normalizedRoomName, "status", "existing room history infer job stopped before restart");
        }

        HistoryJob job = HistoryJob.forRoom(normalizedRoomName, maxJoints, from, to);
        HistoryJob prev = jobs.putIfAbsent(key, job);
        if (prev != null) {
            prev.running.set(false);
            jobs.remove(key, prev);
            postEventToWeb(null, null, normalizedRoomName, "status", "concurrent room history infer job stopped before restart");
            prev = jobs.putIfAbsent(key, job);
            if (prev != null) {
                return false;
            }
        }

        Thread thread = new Thread(() -> dbLoop(job), "infer-db-room-" + normalizedRoomName);
        thread.setDaemon(true);
        job.thread = thread;
        thread.start();

        postEventToWeb(
                null,
                null,
                normalizedRoomName,
                "status",
                "db room history infer started (roomName=" + normalizedRoomName
                        + ", fromUtc=" + from + ", toUtc=" + to + ")"
        );
        return true;
    }

    public boolean stopHistoryInfer(Long sessionId, String clientId) {
        if (sessionId == null || clientId == null || clientId.isBlank()) {
            return false;
        }
        String key = clientJobKey(sessionId, clientId);
        HistoryJob job = jobs.remove(key);
        if (job == null) {
            return false;
        }
        job.running.set(false);
        postEventToWeb(sessionId, clientId, "status", "history infer stopped");
        return true;
    }

    public boolean stopHistoryInferByRoom(String roomName) {
        String normalizedRoomName = normalizeText(roomName);
        if (normalizedRoomName == null) {
            return false;
        }
        String key = roomJobKey(normalizedRoomName);
        HistoryJob job = jobs.remove(key);
        if (job == null) {
            return false;
        }
        job.running.set(false);
        postEventToWeb(null, null, normalizedRoomName, "status", "room history infer stopped");
        return true;
    }

    @PreDestroy
    public void shutdown() {
        for (HistoryJob job : jobs.values()) {
            job.running.set(false);
        }
    }

    private void dbLoop(HistoryJob job) {
        String key = job.key;
        try {
            if (job.roomMode()) {
                queryRoomHistory(job);
            } else {
                queryClientHistory(job);
            }
        } catch (Exception ex) {
            if (job.running.get()) {
                postEventToWeb(job.sessionId, job.clientIdStr, job.roomName, "error",
                        "db history infer error: " + ex.getMessage());
            }
        } finally {
            jobs.remove(key, job);
            postEventToWeb(job.sessionId, job.clientIdStr, job.roomName, "status", "history infer loop exited");
        }
    }

    private void queryClientHistory(HistoryJob job) {
        jdbcTemplate.query(
                """
                SELECT sessionid, clientid, tick, timestamp, room_name, head_x, speech_tick, speech_state
                FROM %s
                WHERE sessionid = ?
                  AND clientid = ?
                  AND timestamp >= ?
                  AND timestamp <= ?
                ORDER BY tick ASC
                """.formatted(TABLE_NAME),
                ps -> {
                    ps.setLong(1, job.sessionId);
                    ps.setLong(2, job.clientId);
                    ps.setLong(3, job.fromUtc.toEpochMilli());
                    ps.setLong(4, job.toUtc.toEpochMilli());
                },
                rs -> {
                    if (!job.running.get()) {
                        return;
                    }
                    handleRow(job, rs);
                });
    }

    private void queryRoomHistory(HistoryJob job) {
        jdbcTemplate.query(
                """
                SELECT sessionid, clientid, tick, timestamp, room_name, head_x, speech_tick, speech_state
                FROM %s
                WHERE room_name = ?
                  AND timestamp >= ?
                  AND timestamp <= ?
                ORDER BY tick ASC, clientid ASC
                """.formatted(TABLE_NAME),
                ps -> {
                    ps.setString(1, job.roomName);
                    ps.setLong(2, job.fromUtc.toEpochMilli());
                    ps.setLong(3, job.toUtc.toEpochMilli());
                },
                rs -> {
                    if (!job.running.get()) {
                        return;
                    }
                    handleRow(job, rs);
                });
    }

    private void handleRow(HistoryJob job, ResultSet rs) throws SQLException {
        Long sessionId = rs.getLong("sessionid");
        if (rs.wasNull()) {
            sessionId = job.sessionId;
        }
        Long clientId = rs.getLong("clientid");
        if (rs.wasNull()) {
            return;
        }
        Long tick = rs.getLong("tick");
        if (rs.wasNull()) {
            return;
        }
        Long timestamp = rs.getLong("timestamp");
        if (rs.wasNull()) {
            timestamp = System.currentTimeMillis();
        }
        Double headX = (Double) rs.getObject("head_x");
        Long speechTick = (Long) rs.getObject("speech_tick");
        String roomName = rs.getString("room_name");
        Object speechStateRaw = rs.getObject("speech_state");
        String speechState = speechStateRaw == null ? null : speechStateRaw.toString();

        ClientWindow window = job.windowFor(clientId);
        if (window.bufferCount == 0) {
            window.currentWindowStartTick = tick;
        }
        window.bufferCount++;
        window.processedCount++;

        if (windowSize <= 1 || window.bufferCount >= windowSize) {
            publishInferenceResult(job, window, sessionId, clientId, timestamp, tick, roomName,
                    headX, speechTick != null, "", speechState);
            window.bufferCount = 0;
            window.currentWindowStartTick = null;
            delayEmit(job);
        }
    }

    private void delayEmit(HistoryJob job) {
        if (historyEmitDelayMs <= 0 || !job.running.get()) {
            return;
        }
        try {
            Thread.sleep(historyEmitDelayMs);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
            job.running.set(false);
        }
    }

    private void publishInferenceResult(
            HistoryJob job,
            ClientWindow window,
            Long sessionId,
            Long clientId,
            Long timestamp,
            Long windowEndTick,
            String roomName,
            Double headX,
            boolean speechMatched,
            String speechEventType,
            String speechState
    ) {
        int score = inferScore();

        String msg = "[INFER] "
                + "score=" + score
                + ", timestamp=" + timestamp
                + ", sessionId=" + sessionId
                + ", roomName=" + nullToEmpty(roomName)
                + ", clientId=" + clientId
                + ", winStartTick=" + window.currentWindowStartTick
                + ", winEndTick=" + windowEndTick
                + ", headX=" + nullToEmpty(headX)
                + ", state=" + nullToEmpty(speechState)
                + ", source=db"
                + ", speechMatched=" + speechMatched
                + ", speechEventType=" + nullToEmpty(speechEventType)
                + ", speechState=" + nullToEmpty(speechState);

        postEventToWeb(sessionId, String.valueOf(clientId), roomName, "progress", msg);
    }

    private int inferScore() {
        return ThreadLocalRandom.current().nextInt(0, 101);
    }

    private void postEventToWeb(Long sessionId, String clientId, String type, String message) {
        postEventToWeb(sessionId, clientId, null, type, message);
    }

    private void postEventToWeb(Long sessionId, String clientId, String roomName, String type, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("sessionId", sessionId);
        body.put("clientId", clientId);
        body.put("roomName", roomName);
        body.put("type", type);
        body.put("message", message);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        try {
            rest.exchange(
                    webServerUrl,
                    HttpMethod.POST,
                    new HttpEntity<>(body, headers),
                    Void.class
            );
        } catch (Exception e) {
            System.out.println("[INFER][DB] webhook failed: " + e.getMessage());
        }
    }

    private static Instant parseUtc(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim();

        try {
            return Instant.parse(v);
        } catch (DateTimeParseException ignored) {
        }

        try {
            long epoch = Long.parseLong(v);
            return Instant.ofEpochMilli(epoch);
        } catch (Exception ignored) {
        }

        try {
            return LocalDateTime.parse(v.replace(" ", "T")).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String nullToEmpty(Double value) {
        return value == null ? "" : value.toString();
    }

    private static String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String clientJobKey(Long sessionId, String clientId) {
        return "client::" + sessionId + "::" + clientId;
    }

    private static String roomJobKey(String roomName) {
        return "room::" + roomName;
    }

    private static class ClientWindow {
        Long currentWindowStartTick = null;
        int bufferCount = 0;
        long processedCount = 0L;
    }

    private static class HistoryJob {
        final String key;
        final Long sessionId;
        final String clientIdStr;
        final Long clientId;
        final String roomName;
        final int maxJoints;
        final String jobId;
        final Instant fromUtc;
        final Instant toUtc;
        final AtomicBoolean running = new AtomicBoolean(true);
        final Map<Long, ClientWindow> windowsByClient = new ConcurrentHashMap<>();
        Thread thread;

        private HistoryJob(String key, Long sessionId, String clientIdStr, Long clientId, String roomName,
                           int maxJoints, Instant fromUtc, Instant toUtc) {
            this.key = key;
            this.sessionId = sessionId;
            this.clientIdStr = clientIdStr;
            this.clientId = clientId;
            this.roomName = roomName;
            this.maxJoints = maxJoints;
            this.fromUtc = fromUtc;
            this.toUtc = toUtc;
            this.jobId = "inference-history-" + key.replace("::", "-") + "-" + UUID.randomUUID();
        }

        static HistoryJob forClient(Long sessionId, String clientIdStr, Long clientId, int maxJoints,
                                    Instant fromUtc, Instant toUtc) {
            return new HistoryJob(clientJobKey(sessionId, clientIdStr), sessionId, clientIdStr, clientId,
                    null, maxJoints, fromUtc, toUtc);
        }

        static HistoryJob forRoom(String roomName, int maxJoints, Instant fromUtc, Instant toUtc) {
            return new HistoryJob(roomJobKey(roomName), null, null, null, roomName, maxJoints, fromUtc, toUtc);
        }

        boolean roomMode() {
            return roomName != null;
        }

        ClientWindow windowFor(Long clientId) {
            return windowsByClient.computeIfAbsent(clientId, ignored -> new ClientWindow());
        }
    }
}
