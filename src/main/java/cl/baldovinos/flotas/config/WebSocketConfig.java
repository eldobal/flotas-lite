package cl.baldovinos.flotas.config;

import cl.baldovinos.flotas.live.LiveSessionTracker;
import cl.baldovinos.flotas.live.LiveSessions;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/** Endpoint /ws con STOMP. Los temas /topic/... los recibe solo quien pasó CONNECT con su token. */
@Configuration
@EnableWebSocketMessageBroker
@EnableScheduling // LiveSessions cierra las conexiones cuyo token venció
class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthInterceptor authInterceptor;
    private final LiveSessions sessions;
    private final List<String> origins;

    WebSocketConfig(StompAuthInterceptor authInterceptor, LiveSessions sessions,
            @Value("${app.cors.allowed-origins}") List<String> origins) {
        this.authInterceptor = authInterceptor;
        this.sessions = sessions;
        this.origins = origins;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins(origins.toArray(String[]::new));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setPreservePublishOrder(true); // dos mensajes seguidos llegan en el orden en que se confirmaron
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.addDecoratorFactory(handler -> new LiveSessionTracker(handler, sessions));
    }
}
