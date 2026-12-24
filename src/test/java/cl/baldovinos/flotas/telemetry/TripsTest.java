package cl.baldovinos.flotas.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TripsTest {

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");

    private final List<Trips.Point> puntos = new ArrayList<>();

    // 0,01 grados de latitud son unos 1,11 km.
    private void punto(int minuto, double lat, double velocidad) {
        puntos.add(new Trips.Point(T0.plusSeconds(minuto * 60L), lat, 0, velocidad));
    }

    @Test
    void unaParadaLargaSeparaDosViajes() {
        punto(0, 0.00, 40);
        punto(1, 0.01, 40);
        punto(2, 0.02, 0);
        punto(12, 0.02001, 0); // ruido del GPS: no suma distancia
        punto(13, 0.03, 40);

        var resumen = Trips.of(puntos);

        assertThat(resumen.stops()).hasSize(1);
        assertThat(resumen.trips()).hasSize(2);
        assertThat(resumen.trips().getFirst().distanceKm()).isCloseTo(2.22, within(0.02));
        assertThat(resumen.distanceKm()).isCloseTo(3.33, within(0.02));
    }

    @Test
    void unaDetencionCortaNoCortaElViaje() {
        punto(0, 0.00, 40);
        punto(1, 0.01, 0);
        punto(10, 0.01, 0);
        punto(11, 0.02, 40);

        var resumen = Trips.of(puntos);

        assertThat(resumen.stops()).isEmpty();
        assertThat(resumen.trips()).hasSize(1);
    }

    @Test
    void unSilencioLargoCortaElViajeYNoSumaElSalto() {
        punto(0, 0.00, 40);
        punto(1, 0.01, 40);
        punto(30, 0.50, 40);
        punto(31, 0.51, 40);

        var resumen = Trips.of(puntos);

        assertThat(resumen.trips()).hasSize(2);
        assertThat(resumen.distanceKm()).isCloseTo(2.22, within(0.02));
    }

    @Test
    void sinLecturasOSoloDetenidoNoHayViajes() {
        assertThat(Trips.of(List.of()).trips()).isEmpty();
        punto(0, 0, 0);
        punto(10, 0, 0);
        assertThat(Trips.of(puntos).trips()).isEmpty();
        assertThat(Trips.of(puntos).stops()).hasSize(1);
    }
}
