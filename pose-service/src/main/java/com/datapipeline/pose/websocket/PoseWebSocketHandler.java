package com.pipeline.pose.websocket;

import com.pipeline.pose.proto.AvatarPoseBatch;
import com.pipeline.pose.service.KafkaProducerService;
import com.google.protobuf.InvalidProtocolBufferException;
import java.io.EOFException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.BinaryWebSocketHandler;

@Component
public class PoseWebSocketHandler extends BinaryWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(PoseWebSocketHandler.class);

    private final KafkaProducerService kafkaProducerService;
    private final long logSampleTicks;

    public PoseWebSocketHandler(
            KafkaProducerService kafkaProducerService,
            @Value("${app.pose.log-sample-ticks:30}") long logSampleTicks) {
        this.kafkaProducerService = kafkaProducerService;
        this.logSampleTicks = Math.max(1L, logSampleTicks);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        log.info("WebSocket connected.");
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        byte[] payload = new byte[message.getPayloadLength()];
        message.getPayload().get(payload);

        try {
            AvatarPoseBatch batch = AvatarPoseBatch.parseFrom(payload);
            String sessionId = String.valueOf(batch.getSessionId());

            kafkaProducerService.publish(sessionId, payload);
            if (batch.getTick() % logSampleTicks == 0) {
                log.info("Received pose batch. SessionId={}, roomName={}, tick={}, frames={}, bytes={}",
                        sessionId, batch.getRoomName(), batch.getTick(), batch.getFramesCount(), payload.length);
            }
        } catch (InvalidProtocolBufferException ex) {
            log.warn("Invalid protobuf payload received. bytes={}",
                    payload.length, ex);
        }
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
