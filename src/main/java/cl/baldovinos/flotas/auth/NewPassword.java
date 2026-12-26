package cl.baldovinos.flotas.auth;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.nio.charset.StandardCharsets;

/** Una clave que se va a guardar. BCrypt no acepta más de 72 bytes, y una letra con tilde ocupa dos. */
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NewPassword.Validador.class)
@interface NewPassword {

    int MINIMO = 12;

    String message() default "debe tener al menos " + MINIMO + " caracteres y no pasar de 72 bytes";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<NewPassword, String> {

        @Override
        public boolean isValid(String clave, ConstraintValidatorContext contexto) {
            return clave != null && clave.strip().length() >= MINIMO
                    && clave.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }
}
