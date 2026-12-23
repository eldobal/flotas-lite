package cl.baldovinos.flotas.telemetry;

/** El vehículo acaba de superar su límite. No se repite mientras siga por encima. */
public record OverspeedEvent(long vehicleId, double speedKmh, double limitKmh, double lat, double lng) {
}
