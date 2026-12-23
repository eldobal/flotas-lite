package cl.baldovinos.flotas.simulator;

import java.util.List;

/** Las rutas de los vehículos de la demo. Son trazados aproximados por Santiago, no rutas reales. */
final class Routes {

    /** Puntos en orden como {latitud, longitud}. */
    record Ruta(String placa, String nombre, double limiteKmh, double cruceroKmh, List<double[]> puntos) {
    }

    static List<Ruta> todas() {
        return List.of(
                new Ruta("SIM-001", "Camión", 60, 55, List.of(
                        p(-33.4378, -70.6504), // Plaza de Armas
                        p(-33.4372, -70.6345), // Baquedano
                        p(-33.4300, -70.6130), // Pedro de Valdivia
                        p(-33.4189, -70.5989))), // Tobalaba
                new Ruta("SIM-002", "Furgón", 70, 75, List.of(
                        p(-33.4590, -70.6823), // Estación Central
                        p(-33.4870, -70.6990), // Pajaritos
                        p(-33.5110, -70.7580))), // Plaza de Maipú
                new Ruta("SIM-003", "Moto", 50, 35, List.of(
                        p(-33.4520, -70.6600), // entra desde el norte
                        p(-33.4620, -70.6610), // dentro del parque
                        p(-33.4740, -70.6600),
                        p(-33.4740, -70.6640),
                        p(-33.4850, -70.6640)))); // sale por el sur
    }

    private static double[] p(double lat, double lng) {
        return new double[] {lat, lng};
    }

    private Routes() {
    }
}
