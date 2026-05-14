package com.pipeline.pose.config;

import com.pipeline.pose.websocket.PoseWebSocketHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final PoseWebSocketHandler poseWebSocketHandler;
    private final String websocketPath;

    public WebSocketConfig(
            PoseWebSocketHandler poseWebSocketHandler,
            @Value("${app.pose.websocket-path}") String websocketPath) {
        this.poseWebSocketHandler = poseWebSocketHandler;
        this.websocketPath = websocketPath;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(poseWebSocketHandler, "/").setAllowedOrigins("*");
        if (!"/".equals(websocketPath)) {
            registry.addHandler(poseWebSocketHandler, websocketPath).setAllowedOrigins("*");
        }
    }
}
