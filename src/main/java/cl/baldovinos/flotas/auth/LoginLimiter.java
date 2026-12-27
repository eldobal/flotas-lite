package cl.baldovinos.flotas.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tras 5 contraseñas malas seguidas para un correo desde una IP, ese correo queda bloqueado 15 minutos desde esa IP:
 * quien conozca un correo ajeno no puede dejar fuera a su dueño. Además, una IP con 50 fallos queda bloqueada entera.
 * shortcut: el contador vive en memoria, así que vale para una sola instancia; con varias, guardarlo en la base o en Redis.
 */
@Component
public class LoginLimiter {

    static final int MAX_FALLOS = 5;
    // Alto: una oficina entera puede salir a internet por la misma IP.
    static final int MAX_FALLOS_POR_IP = 50;
    static final Duration VENTANA = Duration.ofMinutes(15);

    private final Map<Clave, Intentos> porCorreo = new ConcurrentHashMap<>();
    private final Map<String, Intentos> porIp = new ConcurrentHashMap<>();

    public void verificar(String correo, String ip) {
        var ahora = Instant.now();
        if (bloqueado(porCorreo.get(clave(correo, ip)), MAX_FALLOS, ahora)
                || bloqueado(porIp.get(ip), MAX_FALLOS_POR_IP, ahora)) {
            throw new TooManyLoginAttemptsException();
        }
    }

    public void fallo(String correo, String ip) {
        var ahora = Instant.now();
        porCorreo.compute(clave(correo, ip), (k, previo) -> sumar(previo, ahora));
        porIp.compute(ip, (k, previo) -> sumar(previo, ahora));
    }

    /** No descuenta los fallos de la IP: quien tenga una cuenta propia podría reiniciarlos entrando con ella. */
    public void exito(String correo, String ip) {
        porCorreo.remove(clave(correo, ip));
    }

    /** La clave cambió: los fallos anteriores, desde cualquier IP, ya no cuentan. */
    public void olvidar(String correo) {
        porCorreo.keySet().removeIf(k -> k.correo().equals(normalizar(correo)));
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT5M")
    void limpiar() {
        limpiar(Instant.now());
    }

    void limpiar(Instant ahora) {
        porCorreo.values().removeIf(i -> i.vencio(ahora));
        porIp.values().removeIf(i -> i.vencio(ahora));
    }

    int registros() {
        return porCorreo.size() + porIp.size();
    }

    private static boolean bloqueado(Intentos intentos, int maximo, Instant ahora) {
        return intentos != null && intentos.cuenta() >= maximo && !intentos.vencio(ahora);
    }

    private static Intentos sumar(Intentos previo, Instant ahora) {
        return previo == null || previo.vencio(ahora) ? new Intentos(ahora, 1)
                : new Intentos(previo.inicio(), previo.cuenta() + 1);
    }

    private static Clave clave(String correo, String ip) {
        return new Clave(normalizar(correo), ip);
    }

    private static String normalizar(String correo) {
        return correo.strip().toLowerCase(Locale.ROOT);
    }

    private record Clave(String correo, String ip) {
    }

    private record Intentos(Instant inicio, int cuenta) {
        boolean vencio(Instant ahora) {
            return ahora.isAfter(inicio.plus(VENTANA));
        }
    }
}
