package cl.baldovinos.flotas.vehicles;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Spring escribe la implementación: basta con declarar la interfaz. */
public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    List<Vehicle> findAllByOrderByPlate();

    boolean existsByPlate(String plate);

    // Solo la clave: no toca la última posición, así que puede correr mientras el simulador escribe.
    @Transactional
    @Modifying
    @Query("update Vehicle v set v.deviceKeyHash = :hash where v.plate = :plate")
    int updateDeviceKeyHash(@Param("plate") String plate, @Param("hash") String hash);

    // Bloquea la fila hasta el final de la transacción: las lecturas de un mismo vehículo pasan de a una,
    // y cada una ve la velocidad y las zonas que dejó la anterior.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Vehicle> findByDeviceKeyHash(String deviceKeyHash);

    // Una sola sentencia atómica: solo gana la lectura más reciente, aunque lleguen dos a la vez o fuera de orden.
    // Devuelve 0 si la lectura era más antigua que la última posición guardada.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Vehicle v
               set v.lastLat = :lat, v.lastLng = :lng, v.lastSpeedKmh = :speedKmh,
                   v.lastHeading = :heading, v.lastRecordedAt = :recordedAt
             where v.id = :id and (v.lastRecordedAt is null or v.lastRecordedAt < :recordedAt)
            """)
    int updateLastPosition(@Param("id") long id, @Param("lat") double lat, @Param("lng") double lng,
            @Param("speedKmh") double speedKmh, @Param("heading") double heading,
            @Param("recordedAt") Instant recordedAt);
}
