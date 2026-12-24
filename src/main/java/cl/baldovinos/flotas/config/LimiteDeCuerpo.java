package cl.baldovinos.flotas.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rechaza antes de la seguridad los cuerpos de más de 64 KB que declaran su tamaño.
 * shortcut: un cuerpo chunked sin Content-Length no se limita aquí; con un proxy delante, limitarlo allí.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class LimiteDeCuerpo extends OncePerRequestFilter {

    static final long MAX_BYTES = 64 * 1024;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BYTES) {
            response.setStatus(413);
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Payload Too Large\",\"status\":413,"
                    + "\"detail\":\"El cuerpo supera 64 KB\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
