package cl.baldovinos.flotas.common;

/** La clave del GPS no existe, o su vehículo está inactivo. Sin distinguir cuál: no revela vehículos. */
public class InvalidDeviceKeyException extends RuntimeException {

    public InvalidDeviceKeyException() {
        super("Clave de dispositivo inválida o vehículo inactivo");
    }
}
