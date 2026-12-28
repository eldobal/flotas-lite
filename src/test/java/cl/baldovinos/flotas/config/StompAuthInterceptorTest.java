package cl.baldovinos.flotas.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

class StompAuthInterceptorTest {

    private final StompAuthInterceptor interceptor = new StompAuthInterceptor(null, null, null);

    @Test
    void suscribirseSinHaberseConectadoSeRechaza() {
        var cabeceras = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        cabeceras.setDestination("/topic/fleet");
        var mensaje = MessageBuilder.createMessage(new byte[0], cabeceras.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(mensaje, null))
                .isInstanceOf(MessageDeliveryException.class).hasMessageContaining("sin sesión");
    }

    @Test
    void unaCabeceraQueNoEsBearerSeRechaza() {
        var cabeceras = StompHeaderAccessor.create(StompCommand.CONNECT);
        cabeceras.setNativeHeader("Authorization", "Basic abc");
        var mensaje = MessageBuilder.createMessage(new byte[0], cabeceras.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(mensaje, null))
                .isInstanceOf(MessageDeliveryException.class).hasMessageContaining("Falta el token");
    }

    @Test
    void unMensajeInternoQueNoEsStompPasaIgual() {
        var mensaje = MessageBuilder.withPayload("interno").build();

        assertThat(interceptor.preSend(mensaje, null)).isSameAs(mensaje);
    }
}
