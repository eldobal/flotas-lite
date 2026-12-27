package cl.baldovinos.flotas.telemetry;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Parte un recorrido en viajes y paradas. Solo calcula: no toca la base. */
public final class Trips {

    private static final double DETENIDO_KMH = 3;
    private static final Duration PARADA = Duration.ofMinutes(5);
    private static final Duration SILENCIO = Duration.ofMinutes(10);
    private static final double MISMO_LUGAR_KM = 0.1;

    public record Point(Instant recordedAt, double lat, double lng, double speedKmh) {
        boolean detenido() {
            return speedKmh < DETENIDO_KMH;
        }
    }

    public record Trip(Instant start, Instant end, double distanceKm, double maxSpeedKmh) {
    }

    public record Stop(Instant start, Instant end, double lat, double lng) {
    }

    public record Summary(double distanceKm, List<Trip> trips, List<Stop> stops) {
    }

    /** Los puntos deben venir del más antiguo al más nuevo. */
    static Summary of(List<Point> puntos) {
        var viajes = new ArrayList<Trip>();
        var paradas = new ArrayList<Stop>();
        int inicio = 0; // primer punto del viaje en curso
        int i = 0;
        while (i < puntos.size()) {
            if (i > 0 && silencio(puntos.get(i - 1), puntos.get(i))) {
                agregarViaje(viajes, puntos.subList(inicio, i));
                inicio = i;
            }
            int fin = finDeLaDetencion(puntos, i);
            var primero = puntos.get(i);
            var ultimo = puntos.get(fin);
            if (Duration.between(primero.recordedAt(), ultimo.recordedAt()).compareTo(PARADA) >= 0) {
                agregarViaje(viajes, puntos.subList(inicio, i + 1)); // el viaje termina al llegar
                paradas.add(new Stop(primero.recordedAt(), ultimo.recordedAt(), primero.lat(), primero.lng()));
                inicio = fin; // y el siguiente empieza donde terminó la parada
            }
            i = fin + 1;
        }
        agregarViaje(viajes, puntos.subList(inicio, puntos.size()));
        return new Summary(viajes.stream().mapToDouble(Trip::distanceKm).sum(), viajes, paradas);
    }

    /**
     * Último punto en que seguía detenido en el mismo lugar que el punto i; el propio i si no se detuvo ahí.
     * Una lectura suelta con velocidad no la corta si no se alejó. Un silencio sin cambiar de lugar es estar
     * detenido: el GPS se apaga al estacionar.
     */
    private static int finDeLaDetencion(List<Point> puntos, int i) {
        var lugar = puntos.get(i);
        boolean detenido = lugar.detenido();
        int fin = i;
        for (int j = i + 1; j < puntos.size() && distanciaKm(lugar, puntos.get(j)) < MISMO_LUGAR_KM; j++) {
            boolean callado = silencio(puntos.get(j - 1), puntos.get(j));
            if (!detenido && !callado) {
                break; // venía en movimiento: la detención empieza, si acaso, en un punto posterior
            }
            detenido = true;
            if (callado || puntos.get(j).detenido()) {
                fin = j;
            }
        }
        return fin;
    }

    private static boolean silencio(Point a, Point b) {
        return Duration.between(a.recordedAt(), b.recordedAt()).compareTo(SILENCIO) > 0;
    }

    private static void agregarViaje(List<Trip> viajes, List<Point> tramo) {
        if (tramo.size() < 2 || tramo.stream().allMatch(Point::detenido)) {
            return;
        }
        double km = 0;
        double max = 0;
        for (int i = 0; i < tramo.size(); i++) {
            var p = tramo.get(i);
            max = Math.max(max, p.speedKmh());
            // Entre dos lecturas detenidas, la diferencia es el ruido del GPS.
            if (i > 0 && !(p.detenido() && tramo.get(i - 1).detenido())) {
                km += distanciaKm(tramo.get(i - 1), p);
            }
        }
        if (km < MISMO_LUGAR_KM) {
            return; // ruido del GPS: no fue a ninguna parte
        }
        viajes.add(new Trip(tramo.getFirst().recordedAt(), tramo.getLast().recordedAt(), km, max));
    }

    // Haversine: distancia sobre la esfera, con el radio medio de la Tierra.
    static double distanciaKm(Point a, Point b) {
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLng = Math.toRadians(b.lng() - a.lng());
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a.lat())) * Math.cos(Math.toRadians(b.lat())) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * 6371 * Math.asin(Math.sqrt(h));
    }

    private Trips() {
    }
}
