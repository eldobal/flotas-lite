package cl.baldovinos.flotas.config;

import cl.baldovinos.flotas.auth.CurrentUser;
import cl.baldovinos.flotas.auth.CurrentUsers;
import cl.baldovinos.flotas.live.LiveSessions;
import java.security.Principal;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * Controla lo que llega por STOMP. CONNECT valida el JWT: los navegadores no pueden enviar cabeceras al abrir el WebSocket.
 * Los clientes solo escuchan; los mensajes los publica el servidor. Un conductor solo escucha los temas de su vehículo.
 */
@Component
class StompAuthInterceptor implements ChannelInterceptor {

    private final JwtDecoder jwtDecoder;
    private final CurrentUsers currentUsers;
    private final LiveSessions sessions;

    StompAuthInterceptor(JwtDecoder jwtDecoder, CurrentUsers currentUsers, LiveSessions sessions) {
        this.jwtDecoder = jwtDecoder;
        this.currentUsers = currentUsers;
        this.sessions = sessions;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }
        var comando = accessor.getCommand();
        // STOMP es el alias de CONNECT: si no se revisara, una conexión "STOMP" entraría sin token.
        if (StompCommand.CONNECT.equals(comando) || StompCommand.STOMP.equals(comando)) {
            var jwt = decodificar(accessor.getFirstNativeHeader("Authorization"));
            var usuario = usuarioActual(jwt);
            accessor.setUser(new Conectado(jwt));
            sessions.autenticada(accessor.getSessionId(), usuario.id(), jwt.getExpiresAt());
        } else if (StompCommand.SEND.equals(comando) || StompCommand.MESSAGE.equals(comando)) {
            throw new MessageDeliveryException("Los clientes solo escuchan: no pueden enviar mensajes");
        } else if (!StompCommand.DISCONNECT.equals(comando) && !(accessor.getUser() instanceof Conectado)) {
            throw new MessageDeliveryException("Conexión sin sesión autenticada");
        } else if (StompCommand.SUBSCRIBE.equals(comando)) {
            // Se consulta de nuevo: su rol o su vehículo pudieron cambiar mientras se conectaba.
            var usuario = usuarioActual(((Conectado) accessor.getUser()).jwt());
            if (!LiveSessions.puedeEscuchar(usuario, accessor.getDestination())) {
                throw new MessageDeliveryException("No tienes permiso para escuchar este tema");
            }
        }
        return message;
    }

    private Jwt decodificar(String cabecera) {
        if (cabecera == null || !cabecera.startsWith("Bearer ")) {
            throw new MessageDeliveryException("Falta el token: envía Authorization: Bearer <token> en CONNECT");
        }
        try {
            return jwtDecoder.decode(cabecera.substring("Bearer ".length()));
        } catch (JwtException e) {
            throw new MessageDeliveryException("Token inválido o vencido");
        }
    }

    // Rechaza un token anulado, igual que la API REST.
    private CurrentUser usuarioActual(Jwt jwt) {
        try {
            return currentUsers.from(jwt);
        } catch (AuthenticationException e) {
            throw new MessageDeliveryException("Token inválido o vencido");
        }
    }

    private record Conectado(Jwt jwt) implements Principal {
        @Override
        public String getName() {
            return jwt.getSubject();
        }
    }
}
