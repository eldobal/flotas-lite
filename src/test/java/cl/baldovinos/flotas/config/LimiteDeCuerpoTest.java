package cl.baldovinos.flotas.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LimiteDeCuerpoTest {

    @Test
    void sinTamanoDeclaradoElCuerpoLeidoSeEntregaCompleto() throws Exception {
        var recibida = filtrar("señal");

        assertThat(recibida.getReader().readLine()).isEqualTo("señal");
        assertThat(recibida.getInputStream().isReady()).isTrue();
        assertThat(recibida.getInputStream().isFinished()).isTrue();
    }

    @Test
    void elCuerpoTambienSePuedeLeerPorBytes() throws Exception {
        var entrada = filtrar("ok").getInputStream();

        assertThat(entrada.isFinished()).isFalse();
        assertThat(entrada.readAllBytes()).isEqualTo("ok".getBytes(StandardCharsets.UTF_8));
        assertThat(entrada.isFinished()).isTrue();
    }

    /** Pasa por el filtro una petición sin Content-Length y devuelve la que recibe el resto de la cadena. */
    private static HttpServletRequest filtrar(String cuerpo) throws Exception {
        var peticion = new MockHttpServletRequest("POST", "/api/telemetry") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        peticion.setContent(cuerpo.getBytes(StandardCharsets.UTF_8));
        var recibida = new AtomicReference<HttpServletRequest>();
        new LimiteDeCuerpo().doFilter(peticion, new MockHttpServletResponse(),
                (req, res) -> recibida.set((HttpServletRequest) req));
        return recibida.get();
    }
}
