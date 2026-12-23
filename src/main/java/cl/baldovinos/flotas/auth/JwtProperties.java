package cl.baldovinos.flotas.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Se valida al arrancar: si el secreto falta o es corto, la app no inicia. */
@Validated
@ConfigurationProperties("app.jwt")
public record JwtProperties(
        @NotBlank @Size(min = 32) String secret,
        @DefaultValue("PT1H") Duration ttl,
        // Un refresh token vale 30 días desde su último uso.
        @DefaultValue("P30D") Duration refreshTtl) {
}
