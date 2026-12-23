package cl.baldovinos.flotas.geofences;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** Sin Spring ni base de datos: es una función pura. */
class GeofenceTransitionsTest {

    @Test
    void separaEntradasYSalidasEIgnoraLasQueSeMantienen() {
        var cambios = GeofenceTransitions.between(Set.of(1L, 2L), Set.of(2L, 3L));

        assertThat(cambios.entered()).containsExactly(3L);
        assertThat(cambios.exited()).containsExactly(1L);
    }

    @Test
    void sinCambiosNoHayCruces() {
        var cambios = GeofenceTransitions.between(Set.of(1L), Set.of(1L));

        assertThat(cambios.entered()).isEmpty();
        assertThat(cambios.exited()).isEmpty();
    }
}
