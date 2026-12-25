package cl.baldovinos.flotas.simulator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Un vehículo virtual: avanza por su ruta a una velocidad que cambia y vuelve por el mismo camino. */
class SimulatedVehicle {

    record Lectura(double lat, double lng, double speedKmh, double heading) {
    }

    private static final double RADIO_TIERRA_M = 6_371_000;

    private final Routes.Ruta ruta;
    private final Random random;
    private final List<double[]> puntos;
    private final double largoTotalM;
    private double recorridoM;

    SimulatedVehicle(Routes.Ruta ruta, Random random) {
        this.ruta = ruta;
        this.random = random;
        // Ida y vuelta: así, al terminar, ya está en el inicio y no salta.
        this.puntos = new ArrayList<>(ruta.puntos());
        this.puntos.addAll(ruta.puntos().reversed());
        double largo = 0;
        for (int i = 0; i < puntos.size() - 1; i++) {
            largo += distancia(puntos.get(i), puntos.get(i + 1));
        }
        if (largo <= 0) {
            throw new IllegalArgumentException("La ruta " + ruta.placa() + " no tiene largo");
        }
        this.largoTotalM = largo;
    }

    /** Avanza según el tiempo transcurrido y devuelve la nueva lectura. */
    Lectura avanzar(double segundos) {
        // Entre el 40 % y el 110 % del crucero: a veces excede el límite, como un conductor real.
        double velocidad = ruta.cruceroKmh() * (0.4 + 0.7 * random.nextDouble());
        recorridoM = (recorridoM + velocidad / 3.6 * segundos) % largoTotalM;
        return posicion(velocidad);
    }

    private Lectura posicion(double velocidad) {
        double resto = recorridoM;
        for (int i = 0; i < puntos.size() - 1; i++) {
            double[] a = puntos.get(i);
            double[] b = puntos.get(i + 1);
            double tramo = distancia(a, b);
            boolean ultimo = i == puntos.size() - 2;
            if (resto <= tramo || ultimo) {
                double fraccion = tramo == 0 ? 0 : Math.min(resto / tramo, 1);
                return new Lectura(a[0] + (b[0] - a[0]) * fraccion, a[1] + (b[1] - a[1]) * fraccion,
                        velocidad, rumbo(a, b));
            }
            resto -= tramo;
        }
        throw new IllegalStateException("ruta sin tramos: " + ruta.placa());
    }

    /** Distancia en metros entre dos puntos, sobre la superficie terrestre (fórmula de Haversine). */
    static double distancia(double[] a, double[] b) {
        double dLat = Math.toRadians(b[0] - a[0]);
        double dLng = Math.toRadians(b[1] - a[1]);
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a[0])) * Math.cos(Math.toRadians(b[0])) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * RADIO_TIERRA_M * Math.asin(Math.sqrt(h));
    }

    /** Rumbo en grados desde el norte, de 0 a 360 sin incluirlo. */
    static double rumbo(double[] a, double[] b) {
        double dLng = Math.toRadians(b[1] - a[1]);
        double la1 = Math.toRadians(a[0]);
        double la2 = Math.toRadians(b[0]);
        double y = Math.sin(dLng) * Math.cos(la2);
        double x = Math.cos(la1) * Math.sin(la2) - Math.sin(la1) * Math.cos(la2) * Math.cos(dLng);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }
}
