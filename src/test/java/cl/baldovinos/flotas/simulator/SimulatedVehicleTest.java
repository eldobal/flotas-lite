package cl.baldovinos.flotas.simulator;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Lógica pura: sin Spring ni base de datos. La semilla fija hace que la prueba siempre dé lo mismo. */
class SimulatedVehicleTest {

    private static final Routes.Ruta CAMION =
            new Routes.Ruta("T-1", "Camión", 60, 50, List.of(new double[] {0, 0}, new double[] {0, 0.01}));

    @Test
    void laVelocidadQuedaEntreElCuarentaYElCientoDiezPorCientoDelCrucero() {
        var vehiculo = new SimulatedVehicle(CAMION, new Random(42));

        for (int i = 0; i < 500; i++) {
            var lectura = vehiculo.avanzar(2);
            assertThat(lectura.speedKmh()).isBetween(50 * 0.4, 50 * 1.1);
        }
    }

    @Test
    void elRumboEsHaciaElEsteCuandoLaRutaVaHaciaElEste() {
        assertThat(SimulatedVehicle.rumbo(new double[] {0, 0}, new double[] {0, 0.01})).isCloseTo(90, within(0.01));
    }

    @Test
    void alTerminarLaRutaVuelveAlInicioSinSalirDeElla() {
        var vehiculo = new SimulatedVehicle(CAMION, new Random(7));

        // Un tramo de unos 1,1 km: con 100 pasos de 60 s se recorre varias veces la ruta.
        for (int i = 0; i < 100; i++) {
            var lectura = vehiculo.avanzar(60);
            assertThat(lectura.lng()).isBetween(0.0, 0.01);
            assertThat(lectura.lat()).isCloseTo(0, within(0.0001));
        }
    }

    @Test
    void nuncaAvanzaMasDeLoQueDiceSuVelocidad() {
        for (var ruta : Routes.todas()) {
            var vehiculo = new SimulatedVehicle(ruta, new Random(7));
            var antes = vehiculo.avanzar(2);

            // Dos horas: cada ruta se recorre varias veces, ida y vuelta.
            for (int i = 0; i < 3_600; i++) {
                var ahora = vehiculo.avanzar(2);
                double metros = SimulatedVehicle.distancia(new double[] {antes.lat(), antes.lng()},
                        new double[] {ahora.lat(), ahora.lng()});
                assertThat(metros).as(ruta.placa()).isLessThan(ahora.speedKmh() / 3.6 * 2 * 1.01);
                antes = ahora;
            }
        }
    }

    @Test
    void deVueltaElRumboEsElContrario() {
        var vehiculo = new SimulatedVehicle(CAMION, new Random(7));

        // La ruta mide unos 1,1 km y va hacia el este: en 10 minutos alcanza a ir y a volver.
        assertThat(IntStream.range(0, 300).mapToLong(i -> Math.round(vehiculo.avanzar(2).heading())))
                .contains(90L, 270L);
    }

    @Test
    void laDistanciaEntreDosPuntosSeAproximaALaRealEnSantiago() {
        double metros = SimulatedVehicle.distancia(new double[] {-33.4378, -70.6504},
                new double[] {-33.4372, -70.6345});

        assertThat(metros).isCloseTo(1_477, within(20.0)); // Plaza de Armas a Baquedano, unos 1,5 km en línea recta
    }

    private static org.assertj.core.data.Offset<Double> within(double v) {
        return org.assertj.core.data.Offset.offset(v);
    }

    @Test
    void unaRutaSinLargoSeRechaza() {
        var quieta = new Routes.Ruta("T-2", "Quieta", 60, 50, List.of(new double[] {0, 0}, new double[] {0, 0}));
        var azar = new Random(1);

        assertThatThrownBy(() -> new SimulatedVehicle(quieta, azar))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("T-2");
    }
}
