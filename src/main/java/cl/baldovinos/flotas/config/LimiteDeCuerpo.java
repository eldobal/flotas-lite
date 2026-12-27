package cl.baldovinos.flotas.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Rechaza antes de la seguridad los cuerpos de más de 64 KB, declaren o no su tamaño. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class LimiteDeCuerpo extends OncePerRequestFilter {

    static final int MAX_BYTES = 64 * 1024;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BYTES) {
            rechazar(response);
            return;
        }
        // Sin Content-Length (chunked) no se sabe el tamaño: se lee hasta pasar el límite. Un GET no trae cuerpo.
        if (request.getContentLengthLong() < 0 && !"GET".equals(request.getMethod())) {
            byte[] cuerpo = request.getInputStream().readNBytes(MAX_BYTES + 1);
            if (cuerpo.length > MAX_BYTES) {
                rechazar(response);
                return;
            }
            chain.doFilter(new CuerpoLeido(request, cuerpo), response);
            return;
        }
        chain.doFilter(request, response);
    }

    private static void rechazar(HttpServletResponse response) throws IOException {
        response.setStatus(413);
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Payload Too Large\",\"status\":413,"
                + "\"detail\":\"El cuerpo supera 64 KB\"}");
    }

    /** Entrega otra vez el cuerpo que el filtro ya leyó. */
    private static final class CuerpoLeido extends HttpServletRequestWrapper {

        private final ServletInputStream entrada;

        CuerpoLeido(HttpServletRequest request, byte[] cuerpo) {
            super(request);
            var bytes = new ByteArrayInputStream(cuerpo);
            this.entrada = new ServletInputStream() {
                @Override
                public int read() {
                    return bytes.read();
                }

                @Override
                public int read(byte[] destino, int desde, int largo) {
                    return bytes.read(destino, desde, largo);
                }

                @Override
                public boolean isFinished() {
                    return bytes.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }
            };
        }

        @Override
        public ServletInputStream getInputStream() {
            return entrada;
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(entrada, StandardCharsets.UTF_8));
        }
    }
}
