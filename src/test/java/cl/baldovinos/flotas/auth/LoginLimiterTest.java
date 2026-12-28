package cl.baldovinos.flotas.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class LoginLimiterTest {

    private final LoginLimiter limiter = new LoginLimiter();

    @Test
    void quienFallaDesdeOtraIpNoBloqueaAlDueno() {
        fallar("ana@x.cl", "10.0.0.1", 5);

        assertThatThrownBy(() -> limiter.verificar("Ana@x.cl ", "10.0.0.1"))
                .isInstanceOf(TooManyLoginAttemptsException.class);
        assertThatCode(() -> limiter.verificar("ana@x.cl", "10.0.0.2")).doesNotThrowAnyException();
    }

    @Test
    void unaIpQuePruebaMuchosCorreosQuedaBloqueadaAunqueAcierteUno() {
        for (int i = 0; i < 50; i++) {
            limiter.fallo("correo" + i + "@x.cl", "10.0.0.1");
        }
        limiter.exito("propio@x.cl", "10.0.0.1");

        assertThatThrownBy(() -> limiter.verificar("otro@x.cl", "10.0.0.1"))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void cambiarLaClaveQuitaElBloqueoDesdeCualquierIp() {
        fallar("ana@x.cl", "10.0.0.1", 5);
        fallar("ana@x.cl", "10.0.0.2", 5);

        limiter.olvidar("ANA@x.cl");

        assertThatCode(() -> limiter.verificar("ana@x.cl", "10.0.0.1")).doesNotThrowAnyException();
        assertThatCode(() -> limiter.verificar("ana@x.cl", "10.0.0.2")).doesNotThrowAnyException();
    }

    @Test
    void laLimpiezaBorraSoloLoVencido() {
        fallar("ana@x.cl", "10.0.0.1", 1);

        limiter.limpiar(Instant.now());
        assertThat(limiter.registros()).isEqualTo(2);

        limiter.limpiar(Instant.now().plus(LoginLimiter.VENTANA).plusSeconds(1));
        assertThat(limiter.registros()).isZero();
    }

    private void fallar(String correo, String ip, int veces) {
        for (int i = 0; i < veces; i++) {
            limiter.fallo(correo, ip);
        }
    }

    @Test
    void laLimpiezaProgramadaConservaLosFallosRecientes() {
        fallar("ana@x.cl", "10.0.0.1", 1);

        limiter.limpiar();

        assertThat(limiter.registros()).isEqualTo(2);
    }
}
