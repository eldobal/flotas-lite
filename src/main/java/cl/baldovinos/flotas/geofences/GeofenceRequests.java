package cl.baldovinos.flotas.geofences;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Lo que el cliente puede enviar. La forma del polígono se revisa en GeoShapes. */
public final class GeofenceRequests {

    /** Si se omiten, los dos avisos quedan activados. */
    public record Create(
            @NotBlank @Size(max = 100) String name,
            @NotNull GeoPolygon area,
            Boolean alertOnEnter,
            Boolean alertOnExit) {

        public Create {
            alertOnEnter = alertOnEnter == null || alertOnEnter;
            alertOnExit = alertOnExit == null || alertOnExit;
        }
    }

    public record Update(
            @NotBlank @Size(max = 100) String name,
            @NotNull GeoPolygon area,
            @NotNull Boolean alertOnEnter,
            @NotNull Boolean alertOnExit,
            @NotNull Boolean active) {
    }

    private GeofenceRequests() {
    }
}
