package com.example.demo;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ConcurrentMap;

@Service
public class ViewService {

    // subscription key -> emitters. Supports client::{sessionId}::{clientId} and room::{roomName}.
    private final ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
    // browserSessionId -> emitters
    private final ConcurrentMap<String, CopyOnWriteArrayList<SseEmitter>> emittersByBrowserSession = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String sessionId, String clientId, String roomName, String browserSessionId) {
        String key = subscriptionKey(sessionId, clientId, roomName);

        SseEmitter emitter = new SseEmitter(0L);
        emitters.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(emitter);
        if (browserSessionId != null && !browserSessionId.isBlank()) {
            emittersByBrowserSession.computeIfAbsent(browserSessionId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        }

        emitter.onCompletion(() -> remove(key, browserSessionId, emitter));
        emitter.onTimeout(() -> remove(key, browserSessionId, emitter));
        emitter.onError(e -> remove(key, browserSessionId, emitter));

        // 연결 확인용
        try {
            emitter.send(SseEmitter.event().name("message").data("subscribed (" + key + ")"));
        } catch (Exception ignore) {}

        return emitter;
    }

    public void publish(ViewController.InferEvent ev) {
        if (ev == null) return;

        String eventName = (ev.type() == null || ev.type().isBlank()) ? "message" : ev.type();
        String payload = (ev.message() == null) ? "" : ev.message();

        Set<String> keys = publishKeys(ev);
        for (String key : keys) {
            sendToKey(key, eventName, payload);
        }
    }

    private void sendToKey(String key, String eventName, String payload) {
        var list = emitters.get(key);
        if (list == null) return;

        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload));
            } catch (Exception e) {
                remove(key, null, emitter);
                try { emitter.complete(); } catch (Exception ignore) {}
            }
        }
    }

    public void closeAllForBrowserSession(String browserSessionId) {
        if (browserSessionId == null || browserSessionId.isBlank()) {
            return;
        }
        var list = emittersByBrowserSession.remove(browserSessionId);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            try { emitter.complete(); } catch (Exception ignore) {}
        }
    }

    private void remove(String key, String browserSessionId, SseEmitter emitter) {
        var list = emitters.get(key);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) emitters.remove(key);
        }
        if (browserSessionId != null && !browserSessionId.isBlank()) {
            var browserList = emittersByBrowserSession.get(browserSessionId);
            if (browserList != null) {
                browserList.remove(emitter);
                if (browserList.isEmpty()) {
                    emittersByBrowserSession.remove(browserSessionId);
                }
            }
        }
    }

    private static Set<String> publishKeys(ViewController.InferEvent ev) {
        Set<String> keys = new LinkedHashSet<>();
        if (hasText(ev.sessionId()) && hasText(ev.clientId())) {
            keys.add(clientKey(ev.sessionId(), ev.clientId()));
        }
        if (hasText(ev.roomName())) {
            keys.add(roomKey(ev.roomName()));
        }
        return keys;
    }

    private static String subscriptionKey(String sessionId, String clientId, String roomName) {
        if (hasText(roomName) && !hasText(sessionId) && !hasText(clientId)) {
            return roomKey(roomName);
        }
        return clientKey(sessionId, clientId);
    }

    private static String clientKey(String sessionId, String clientId) {
        return "client::" + sessionId + "::" + clientId;
    }

    private static String roomKey(String roomName) {
        return "room::" + roomName.trim();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
