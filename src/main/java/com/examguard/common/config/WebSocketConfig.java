package com.examguard.common.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final TopicAuthInterceptor topicAuthInterceptor;
    private final List<String> allowedOrigins;

    public WebSocketConfig(
        TopicAuthInterceptor topicAuthInterceptor,
        @Value("${examguard.cors.allowed-origins:}") List<String> allowedOrigins
    ) {
        this.topicAuthInterceptor = topicAuthInterceptor;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        String[] patterns = (allowedOrigins == null || allowedOrigins.isEmpty())
            ? new String[]{"*"}
            : allowedOrigins.toArray(String[]::new);

        registry.addEndpoint("/ws")
            .addInterceptors(new HttpSessionHandshakeInterceptor())
            .setAllowedOriginPatterns(patterns);

        registry.addEndpoint("/ws-sockjs")
            .addInterceptors(new HttpSessionHandshakeInterceptor())
            .setAllowedOriginPatterns(patterns)
            .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(topicAuthInterceptor);
    }
}
