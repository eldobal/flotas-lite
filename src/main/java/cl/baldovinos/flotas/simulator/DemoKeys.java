package cl.baldovinos.flotas.simulator;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Claves GPS de los vehículos demo: HMAC de la placa con DEMO_PASSWORD. Así no hay ninguna clave escrita en el código. */
final class DemoKeys {

    static String claveDe(String clave, String placa) {
        if (clave == null || clave.isBlank()) {
            throw new IllegalStateException("Define DEMO_PASSWORD para el perfil demo");
        }
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return "demo-" + HexFormat.of().formatHex(mac.doFinal(placa.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private DemoKeys() {
    }
}
