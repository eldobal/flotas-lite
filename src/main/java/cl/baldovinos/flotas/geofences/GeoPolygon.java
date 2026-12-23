package cl.baldovinos.flotas.geofences;

import java.util.List;

/** Un polígono GeoJSON: lista de anillos, cada anillo una lista de puntos [longitud, latitud]. */
public record GeoPolygon(String type, List<List<List<Double>>> coordinates) {
}
