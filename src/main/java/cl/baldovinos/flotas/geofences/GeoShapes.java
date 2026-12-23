package cl.baldovinos.flotas.geofences;

import cl.baldovinos.flotas.common.InvalidAreaException;
import java.util.List;

/** Revisa la forma de un polígono GeoJSON antes de enviarlo a la base. */
final class GeoShapes {

    static void validate(GeoPolygon polygon) {
        require("Polygon".equals(polygon.type()), "type debe ser Polygon");
        require(polygon.coordinates() != null && !polygon.coordinates().isEmpty(), "faltan las coordenadas");
        polygon.coordinates().forEach(GeoShapes::validateRing);
    }

    private static void validateRing(List<List<Double>> ring) {
        require(ring != null && ring.size() >= 4, "cada anillo necesita al menos 4 puntos");
        for (var point : ring) {
            require(point != null && point.size() == 2 && inRange(point.get(0), 180) && inRange(point.get(1), 90),
                    "cada punto debe ser [longitud, latitud] y estar dentro de rango");
        }
        require(ring.getFirst().equals(ring.getLast()), "el último punto debe ser igual al primero");
    }

    private static boolean inRange(Double value, double max) {
        return value != null && Math.abs(value) <= max;
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new InvalidAreaException(message);
        }
    }

    private GeoShapes() {
    }
}
