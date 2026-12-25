package cl.baldovinos.flotas.auth;

import jakarta.validation.constraints.Email;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** El primer administrador. Vacío = no se crea. */
@Validated
@ConfigurationProperties("app.admin")
public record AdminProperties(@DefaultValue("") @Email String email, @DefaultValue("") String password) {
}
