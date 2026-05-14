package com.pipeline.speech.config;

import com.pipeline.speech.websocket.SpeechWebSocketHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final SpeechWebSocketHandler speechWebSocketHandler;
    private final String websocketPath;

    public WebSocketConfig(
            SpeechWebSocketHandler speechWebSocketHandler,
            @Value("${app.speech.websocket-path}") String websocketPath) {
        this.speechWebSocketHandler = speechWebSocketHandler;
        this.websocketPath = websocketPath;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(speechWebSocketHandler, websocketPath).setAllowedOrigins("*");
    }
}
