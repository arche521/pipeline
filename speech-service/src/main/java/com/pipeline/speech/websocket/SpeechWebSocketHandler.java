package com.pipeline.speech.websocket;

import com.pipeline.speech.service.SpeechKafkaProducerService;
import java.io.EOFException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

@Component
public class SpeechWebSocketHandler extends AbstractWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(SpeechWebSocketHandler.class);

    private final SpeechKafkaProducerService producerService;

    public SpeechWebSocketHandler(SpeechKafkaProducerService producerService) {
        this.producerService = producerService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        log.info("WebSocket connected.");
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        handlePayload(message.getPayload().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        byte[] payload = new byte[message.getPayloadLength()];
        message.getPayload().get(payload);
        handlePayload(payload);
    }

    private void handlePayload(byte[] payload) {
        String raw = new String(payload, StandardCharsets.UTF_8);
        String[] lines = raw.split("\\R");
        int published = 0;

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            producerService.publish(trimmed.getBytes(StandardCharsets.UTF_8));
            published++;
        }

        log.debug("Processed speech message. lines={}, bytes={}",
                published, payload.length);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        // Client process kill / abrupt disconnect commonly shows up as EOF on the server side.
        // It's noisy as ERROR in normal operation, so downgrade it.
        if (exception instanceof EOFException || exception.getCause() instanceof EOFException) {
            log.info("WebSocket transport closed by peer (EOF).");
            return;
        }

        log.error("WebSocket transport error.", exception);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.info("WebSocket disconnected. code={}, reason={}",
                status.getCode(), status.getReason());
    }
}
