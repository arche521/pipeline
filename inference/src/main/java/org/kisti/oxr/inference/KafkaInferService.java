package org.kisti.oxr.inference;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.errors.WakeupException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class KafkaInferService {

    private static final int HEAD_JOINT_INDEX = 6;

    private final ObjectMapper objectMapper;
    private final RestTemplate rest = new RestTemplate();
    private final Map<String, TailJob> jobs = new ConcurrentHashMap<>();

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Value("${infer.kafka.topic:pose-speech-join-topic}")
    private String kafkaTopic;

    @Value("${infer.kafka.auto-offset-reset:latest}")
    private String autoOffsetReset;

    @Value("${infer.kafka.poll-ms:200}")
    private long kafkaPollMs;

    @Value("${infer.window-size:10}")
    private int windowSize;

    @Value("${infer.web-server-url}")
    private String webServerUrl;

    public KafkaInferService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public boolean startRealtimeInfer(Long sessionId, String clientId, int maxJoints) {
        if (sessionId == null || clientId == null || clientId.isBlank()) {
            return false;
        }

        Long clientIdLong;
        try {
            clientIdLong = Long.parseLong(clientId);
        } catch (Exception e) {
            System.out.println("[INFER] invalid clientId (must be number): " + clientId);
            return false;
        }

        String key = clientJobKey(sessionId, clientId);
        TailJob existing = jobs.remove(key);
        if (existing != null) {
            stopJob(existing);
            postEventToWeb(sessionId, clientId, "status", "existing infer job stopped before restart");
        }

        TailJob job = TailJob.forClient(sessionId, clientId, clientIdLong, maxJoints);
        TailJob prev = jobs.putIfAbsent(key, job);
        if (prev != null) {
            stopJob(prev);
            jobs.remove(key, prev);
            postEventToWeb(sessionId, clientId, "status", "concurrent infer job stopped before restart");
            prev = jobs.putIfAbsent(key, job);
            if (prev != null) {
                return false;
            }
        }

        Thread thread = new Thread(() -> kafkaLoop(job), "infer-kafka-" + sessionId + "-" + clientId);
        thread.setDaemon(true);
        job.thread = thread;
        thread.start();

        postEventToWeb(
                sessionId,
                clientId,
                "status",
                "kafka infer started (topic=" + kafkaTopic
                        + ", bootstrapServers=" + bootstrapServers
                        + ", autoOffsetReset=" + autoOffsetReset + ")"
        );
        return true;
    }

    public boolean startRealtimeInferByRoom(String roomName, int maxJoints) {
        String normalizedRoomName = normalizeText(roomName);
        if (normalizedRoomName == null) {
            return false;
        }

        String key = roomJobKey(normalizedRoomName);
        TailJob existing = jobs.remove(key);
        if (existing != null) {
            stopJob(existing);
            postEventToWeb(null, null, normalizedRoomName, "status", "existing room infer job stopped before restart");
        }

        TailJob job = TailJob.forRoom(normalizedRoomName, maxJoints);
        TailJob prev = jobs.putIfAbsent(key, job);
        if (prev != null) {
            stopJob(prev);
            jobs.remove(key, prev);
            postEventToWeb(null, null, normalizedRoomName, "status", "concurrent room infer job stopped before restart");
            prev = jobs.putIfAbsent(key, job);
            if (prev != null) {
                return false;
            }
        }

        Thread thread = new Thread(() -> kafkaLoop(job), "infer-kafka-room-" + normalizedRoomName);
        thread.setDaemon(true);
        job.thread = thread;
        thread.start();

        postEventToWeb(
                null,
                null,
                normalizedRoomName,
                "status",
                "kafka room infer started (roomName=" + normalizedRoomName
                        + ", topic=" + kafkaTopic
                        + ", bootstrapServers=" + bootstrapServers
                        + ", autoOffsetReset=" + autoOffsetReset + ")"
        );
        return true;
    }

    public boolean stopRealtimeInfer(Long sessionId, String clientId) {
        if (sessionId == null || clientId == null || clientId.isBlank()) {
            return false;
        }

        String key = clientJobKey(sessionId, clientId);
        TailJob job = jobs.remove(key);
        if (job == null) {
            return false;
        }

        stopJob(job);
        postEventToWeb(sessionId, clientId, "status", "infer stopped");
        return true;
    }

    public boolean stopRealtimeInferByRoom(String roomName) {
        String normalizedRoomName = normalizeText(roomName);
        if (normalizedRoomName == null) {
            return false;
        }

        String key = roomJobKey(normalizedRoomName);
        TailJob job = jobs.remove(key);
        if (job == null) {
            return false;
        }

        stopJob(job);
        postEventToWeb(null, null, normalizedRoomName, "status", "room infer stopped");
        return true;
    }

    private void stopJob(TailJob job) {
        job.running.set(false);
        KafkaConsumer<String, String> consumer = job.consumer;
        if (consumer != null) {
            consumer.wakeup();
        }

        Thread thread = job.thread;
        if (thread != null && thread.isAlive()) {
            thread.interrupt();
            try {
                thread.join(2000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public boolean startHistoryInfer(Long sessionId, String clientId, int maxJoints) {
        if (sessionId == null || clientId == null || clientId.isBlank()) {
            return false;
        }

        System.out.println("[INFER] history start requested. sessionId=" + sessionId
                + ", clientId=" + clientId
                + ", maxJoints=" + maxJoints
                + " (not implemented yet)");

        postEventToWeb(sessionId, clientId, "status", "history infer start requested (not implemented yet)");
        return false;
    }

    public boolean stopHistoryInfer(Long sessionId, String clientId) {
        if (sessionId == null || clientId == null || clientId.isBlank()) {
            return false;
        }

        System.out.println("[INFER] history stop requested. sessionId=" + sessionId
                + ", clientId=" + clientId
                + " (not implemented yet)");

        postEventToWeb(sessionId, clientId, "status", "history infer stop requested (not implemented yet)");
        return false;
    }

    @PreDestroy
    public void shutdown() {
        for (TailJob job : jobs.values()) {
            job.running.set(false);
            KafkaConsumer<String, String> consumer = job.consumer;
            if (consumer != null) {
                consumer.wakeup();
            }
        }
    }

    private void kafkaLoop(TailJob job) {
        String key = job.key;

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProperties(job))) {
            job.consumer = consumer;
            consumer.subscribe(List.of(kafkaTopic));

            System.out.println("[INFER] Kafka consumer started. sessionId=" + job.sessionId
                    + ", roomName=" + job.roomName
                    + ", clientId=" + job.clientId
                    + ", topic=" + kafkaTopic
                    + ", groupId=" + job.groupId);

            while (job.running.get()) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(kafkaPollMs));
                for (ConsumerRecord<String, String> record : records) {
                    if (!job.running.get()) {
                        break;
                    }

                    handleRecord(job, record);
                }
            }
        } catch (WakeupException ex) {
            if (job.running.get()) {
                postEventToWeb(job.sessionId, job.clientIdStr, job.roomName, "error",
                        "kafka consumer wakeup error: " + ex.getMessage());
            }
        } catch (Exception ex) {
            if (job.running.get()) {
                postEventToWeb(job.sessionId, job.clientIdStr, job.roomName, "error",
                        "kafka infer error: " + ex.getMessage());
            }
        } finally {
            job.consumer = null;
            jobs.remove(key, job);
            postEventToWeb(job.sessionId, job.clientIdStr, job.roomName, "status", "infer loop exited");
            System.out.println("[INFER] Kafka consumer stopped. sessionId=" + job.sessionId
                    + ", roomName=" + job.roomName
                    + ", clientId=" + job.clientId);
        }
    }

    private void handleRecord(TailJob job, ConsumerRecord<String, String> record) throws Exception {
        JsonNode root = objectMapper.readTree(record.value());
        Long sessionId = longValue(root, "sessionId");
        Long clientId = longValue(root, "clientId");
        String roomName = normalizeText(textValue(root, "roomName"));

        Long tick = longValue(root, "tick");
        if (clientId == null || tick == null || !matchesJob(job, sessionId, clientId, roomName)) {
            return;
        }

        Long timestamp = longValue(root, "timestamp");
        if (timestamp == null) {
            timestamp = System.currentTimeMillis();
        }

        JsonNode speech = root.path("speech");
        boolean speechMatched = speech.path("matched").asBoolean(false);
        Long speechTick = longValue(speech, "tick");
        String speechEventType = textValue(speech, "eventType");
        String speechState = textValue(speech, "state");
        Double headX = headWorldX(root);

        System.out.println("[INFER] Kafka joined record. sessionId=" + sessionId
                + ", roomName=" + roomName
                + ", clientId=" + clientId
                + ", tick=" + tick
                + ", headX=" + headX
                + ", speechMatched=" + speechMatched
                + ", speechTick=" + speechTick
                + ", speechEventType=" + speechEventType
                + ", speechState=" + speechState
                + ", partition=" + record.partition()
                + ", offset=" + record.offset());

        ClientWindow window = job.windowFor(clientId);
        if (window.bufferCount == 0) {
            window.currentWindowStartTick = tick;
        }

        window.lastReadTick = tick;
        window.processedCount++;
        window.bufferCount++;

        if (windowSize <= 1 || window.bufferCount >= windowSize) {
            publishInferenceResult(job, window, sessionId, clientId, timestamp, tick, roomName, headX,
                    speechMatched, speechEventType, speechState);
            window.bufferCount = 0;
            window.currentWindowStartTick = null;
        }
    }

    private void publishInferenceResult(
            TailJob job,
            ClientWindow window,
            Long sessionId,
            Long clientId,
            Long timestamp,
            Long windowEndTick,
            String roomName,
            Double headX,
            boolean speechMatched,
            String speechEventType,
            String speechState) {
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
                + ", source=kafka"
                + ", speechMatched=" + speechMatched
                + ", speechEventType=" + nullToEmpty(speechEventType)
                + ", speechState=" + nullToEmpty(speechState);

        System.out.println("msg=" + msg);
        postEventToWeb(sessionId, String.valueOf(clientId), roomName, "progress", msg);
    }

    private int inferScore() {

        // To be implemented by KAIST..
        return ThreadLocalRandom.current().nextInt(0, 101);
    }

    private Properties consumerProperties(TailJob job) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, job.groupId);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, autoOffsetReset);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, "100");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "true");
        return props;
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
            System.out.println("[INFER] webhook failed: " + e.getMessage());
        }
    }

    private static Long longValue(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asLong();
    }

    private static String textValue(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static Double doubleValue(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() || !value.isNumber() ? null : value.asDouble();
    }

    private static Double headWorldX(JsonNode root) {
        Double worldX = doubleValue(root.path("pose").path("joints").path(HEAD_JOINT_INDEX).path("pos"), "x");
        if (worldX != null) {
            return worldX;
        }

        return doubleValue(root.path("pose").path("headLocal").path("pos"), "x");
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String nullToEmpty(Double value) {
        return value == null ? "" : value.toString();
    }

    private static boolean matchesJob(TailJob job, Long sessionId, Long clientId, String roomName) {
        if (job.roomMode()) {
            return roomName != null && roomName.equals(job.roomName);
        }
        return job.sessionId.equals(sessionId) && job.clientId.equals(clientId);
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
        Long lastReadTick = null;
        Long currentWindowStartTick = null;
        int bufferCount = 0;
        long processedCount = 0L;
    }

    private static class TailJob {
        final String key;
        final Long sessionId;
        final String clientIdStr;
        final Long clientId;
        final String roomName;
        final int maxJoints;
        final String groupId;
        final AtomicBoolean running = new AtomicBoolean(true);
        final Map<Long, ClientWindow> windowsByClient = new ConcurrentHashMap<>();
        volatile KafkaConsumer<String, String> consumer;
        Thread thread;

        private TailJob(String key, Long sessionId, String clientIdStr, Long clientId, String roomName, int maxJoints) {
            this.key = key;
            this.sessionId = sessionId;
            this.clientIdStr = clientIdStr;
            this.clientId = clientId;
            this.roomName = roomName;
            this.maxJoints = maxJoints;
            this.groupId = key.replace("::", "-") + "-" + UUID.randomUUID();
        }

        static TailJob forClient(Long sessionId, String clientIdStr, Long clientId, int maxJoints) {
            return new TailJob(clientJobKey(sessionId, clientIdStr), sessionId, clientIdStr, clientId, null, maxJoints);
        }

        static TailJob forRoom(String roomName, int maxJoints) {
            return new TailJob(roomJobKey(roomName), null, null, null, roomName, maxJoints);
        }

        boolean roomMode() {
            return roomName != null;
        }

        ClientWindow windowFor(Long clientId) {
            return windowsByClient.computeIfAbsent(clientId, ignored -> new ClientWindow());
        }
    }
}
