package cl.baldovinos.flotas.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Tras 5 contraseñas malas seguidas para un correo, ese correo queda bloqueado 15 minutos.
 * shortcut: el contador vive en memoria, así que vale para una sola instancia; con varias, guardarlo en la base o en Redis.
 */
@Component
public class LoginLimiter {

    static final int MAX_FALLOS = 5;
    static final Duration VENTANA = Duration.ofMinutes(15);

    private final Map<String, Intentos> porCorreo = new ConcurrentHashMap<>();

    public void verificar(String correo) {
        var intentos = porCorreo.get(clave(correo));
        if (intentos != null && intentos.bloqueado(Instant.now())) {
            throw new TooManyLoginAttemptsException();
        }
    }

    public void fallo(String correo) {
        var ahora = Instant.now();
        porCorreo.compute(clave(correo), (k, previo) ->
                previo == null || previo.vencio(ahora) ? new Intentos(ahora, 1) : previo.mas());
    }

    public void exito(String correo) {
        porCorreo.remove(clave(correo));
    }

    private static String clave(String correo) {
        return correo.strip().toLowerCase(Locale.ROOT);
    }

    private record Intentos(Instant inicio, int cuenta) {
        boolean vencio(Instant ahora) {
            return ahora.isAfter(inicio.plus(VENTANA));
        }

        boolean bloqueado(Instant ahora) {
            return cuenta >= MAX_FALLOS && !vencio(ahora);
        }

        Intentos mas() {
            return new Intentos(inicio, cuenta + 1);
        }
    }
}
