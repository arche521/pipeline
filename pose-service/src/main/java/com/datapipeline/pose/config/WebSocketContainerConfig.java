package com.pipeline.pose.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

@Configuration
public class WebSocketContainerConfig {

    @Bean
    public ServletServerContainerFactoryBean poseWebSocketContainer(
            @Value("${app.pose.ws-max-binary-bytes:131072}") int maxBinaryBytes,
            @Value("${app.pose.ws-max-text-bytes:131072}") int maxTextBytes) {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxBinaryMessageBufferSize(maxBinaryBytes);
        container.setMaxTextMessageBufferSize(maxTextBytes);
        return container;
    }
}

