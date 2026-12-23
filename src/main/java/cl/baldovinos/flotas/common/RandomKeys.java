package cl.baldovinos.flotas.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** Secretos aleatorios (claves de GPS y refresh tokens). Se guarda su hash, nunca el valor. */
public final class RandomKeys {

    private static final SecureRandom RANDOM = new SecureRandom();

    public static String generate() {
        var bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // SHA-256 basta: la clave es aleatoria (imposible de adivinar) y hay que poder buscarla por su hash.
    public static String hash(String key) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private RandomKeys() {
    }
}
