package cl.baldovinos.flotas.telemetry;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.time.Duration;
import java.time.Instant;

/** La hora que informa un GPS. Con el reloj adelantado podría bloquear la última posición durante horas. */
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = HoraDeGps.Validador.class)
@interface HoraDeGps {

    String message() default "debe estar entre el año 2000 y 5 minutos en el futuro";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<HoraDeGps, Instant> {

        private static final Instant MINIMA = Instant.parse("2000-01-01T00:00:00Z");

        @Override
        public boolean isValid(Instant hora, ConstraintValidatorContext contexto) {
            return hora == null
                    || (hora.isAfter(MINIMA) && hora.isBefore(Instant.now().plus(Duration.ofMinutes(5))));
        }
    }
}
