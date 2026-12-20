package org.gipsybuho.recetasfamiliares.chat;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/**
 * Configuracion WebSocket/STOMP para el chat familiar (fase 1).
 * Broker simple embebido (basta para 1 familia / servidor domestico, YAGNI).
 * Solo entrega: los clientes se suscriben a {@code /topic/...} y envian por REST.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final ChatStompAuthChannelInterceptor authChannelInterceptor;
    private final ChatSessions sessions;
    private final List<String> allowedOriginPatterns;

    public WebSocketConfig(
            ChatStompAuthChannelInterceptor authChannelInterceptor,
            ChatSessions sessions,
            @Value("${app.websocket.allowed-origin-patterns:*}") String allowedOriginPatterns
    ) {
        this.authChannelInterceptor = authChannelInterceptor;
        this.sessions = sessions;
        this.allowedOriginPatterns = parseCsv(allowedOriginPatterns);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(allowedOriginPatterns.toArray(String[]::new));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // El broker debe terminar el SUBSCRIBE antes del DISCONNECT de esa sesion.
        // Consultas y errores STOMP comparten hilos Tomcat con REST. Si crece la carga,
        // revisar limites por usuario y frecuencia de SUBSCRIBE, hoy sin tope propio.
        registration.executor(new SyncTaskExecutor()).interceptors(authChannelInterceptor, sessions);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.addDecoratorFactory(sessions);
    }

    private List<String> parseCsv(String value) {
        if (value == null || value.isBlank()) {
            return List.of("*");
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isBlank())
                .toList();
    }
}
