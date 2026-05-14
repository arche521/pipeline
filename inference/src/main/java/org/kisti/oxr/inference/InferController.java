package org.kisti.oxr.inference;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@CrossOrigin(origins = "*")
@RestController
public class InferController {

    private final KafkaInferService kafkaService;
    private final DbInferService dbService;

    public InferController(KafkaInferService kafkaService, DbInferService dbService) {
        this.kafkaService = kafkaService;
        this.dbService = dbService;
    }

    @PostMapping("/api/v1/inference/realtime")
    public ResponseEntity<StartResponse> startRealtime(@RequestBody StartRequest req) {
        Long sessionId = req.sessionId();
        String clientId = norm(req.clientId());
        String roomName = norm(req.roomName());

        int maxJoints = req.maxJoints() == null ? 5 : clamp(req.maxJoints(), 1, 200);

        if (roomName != null && sessionId == null && clientId == null) {
            boolean ok = kafkaService.startRealtimeInferByRoom(roomName, maxJoints);
            return ResponseEntity.ok(new StartResponse(ok, ok ? "Start room inference.." : "already running"));
        }

        if (sessionId == null || clientId == null) {
            return ResponseEntity.badRequest()
                    .body(new StartResponse(false, "sessionId and clientId are required"));
        }
        if (sessionId < 0) {
            return ResponseEntity.badRequest()
                    .body(new StartResponse(false, "sessionId must be >= 0"));
        }

        boolean ok = kafkaService.startRealtimeInfer(sessionId, clientId, maxJoints);
        return ResponseEntity.ok(new StartResponse(ok, ok ? "Start inference.." : "already running"));
    }

    @DeleteMapping("/api/v1/inference/realtime")
    public ResponseEntity<StopResponse> stopRealtime(@RequestBody StopRequest req) {
        Long sessionId = req.sessionId();
        String clientId = norm(req.clientId());
        String roomName = norm(req.roomName());

        if (roomName != null && sessionId == null && clientId == null) {
            boolean stopped = kafkaService.stopRealtimeInferByRoom(roomName);
            return ResponseEntity.ok(new StopResponse(true, stopped ? "Stop room inference.." : "not running"));
        }

        if (sessionId == null || clientId == null) {
            return ResponseEntity.badRequest()
                    .body(new StopResponse(false, "sessionId and clientId are required"));
        }
        if (sessionId < 0) {
            return ResponseEntity.badRequest()
                    .body(new StopResponse(false, "sessionId must be >= 0"));
        }

        boolean stopped = kafkaService.stopRealtimeInfer(sessionId, clientId);
        return ResponseEntity.ok(new StopResponse(true, stopped ? "Stop inference.." : "not running"));
    }

    @PostMapping("/api/v1/inference/history")
    public ResponseEntity<StartResponse> startHistory(@RequestBody StartRequest req) {
        Long sessionId = req.sessionId();
        String clientId = norm(req.clientId());
        String roomName = norm(req.roomName());

        int maxJoints = req.maxJoints() == null ? 5 : clamp(req.maxJoints(), 1, 200);

        String fromUtc = norm(req.fromUtc());
        String toUtc = norm(req.toUtc());
        if (fromUtc == null || toUtc == null) {
            return ResponseEntity.badRequest()
                    .body(new StartResponse(false, "fromUtc and toUtc are required for history inference"));
        }

        if (roomName != null && sessionId == null) {
            boolean ok = dbService.startHistoryInferByRoom(roomName, maxJoints, fromUtc, toUtc);
            return ResponseEntity.ok(new StartResponse(ok,
                    ok ? "Start room history inference.." : "invalid history request or already running"));
        }

        if (sessionId == null || clientId == null) {
            return ResponseEntity.badRequest()
                    .body(new StartResponse(false, "sessionId and clientId are required"));
        }
        if (sessionId < 0) {
            return ResponseEntity.badRequest()
                    .body(new StartResponse(false, "sessionId must be >= 0"));
        }

        boolean ok = dbService.startHistoryInfer(sessionId, clientId, maxJoints, fromUtc, toUtc);
        return ResponseEntity.ok(new StartResponse(ok,
                ok ? "Start history inference.." : "invalid history request or already running"));
    }

    @DeleteMapping("/api/v1/inference/history")
    public ResponseEntity<StopResponse> stopHistory(@RequestBody StopRequest req) {
        Long sessionId = req.sessionId();
        String clientId = norm(req.clientId());
        String roomName = norm(req.roomName());

        if (roomName != null && sessionId == null) {
            boolean stopped = dbService.stopHistoryInferByRoom(roomName);
            return ResponseEntity.ok(new StopResponse(stopped,
                    stopped ? "Stop room history inference.." : "not running"));
        }

        if (sessionId == null || clientId == null) {
            return ResponseEntity.badRequest()
                    .body(new StopResponse(false, "sessionId and clientId are required"));
        }
        if (sessionId < 0) {
            return ResponseEntity.badRequest()
                    .body(new StopResponse(false, "sessionId must be >= 0"));
        }

        boolean stopped = dbService.stopHistoryInfer(sessionId, clientId);
        return ResponseEntity.ok(new StopResponse(stopped,
                stopped ? "Stop history inference.." : "not running"));
    }

    public record StartRequest(
            Long sessionId,
            String clientId,
            String roomName,
            Integer maxJoints,
            String fromUtc,
            String toUtc
    ) {}
    public record StopRequest(Long sessionId, String clientId, String roomName) {}
    public record StartResponse(boolean ok, String message) {}
    public record StopResponse(boolean ok, String message) {}

    private static String norm(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.isEmpty() ? null : s;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

}
