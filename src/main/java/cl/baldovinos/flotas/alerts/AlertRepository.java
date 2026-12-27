package cl.baldovinos.flotas.alerts;

import cl.baldovinos.flotas.vehicles.Vehicle;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertRepository extends JpaRepository<Alert, Long> {

    List<Alert> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    List<Alert> findByAcknowledgedAtIsNullOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Query("""
            select a from Alert a
             where a.vehicleId = :vehicleId and (:onlyOpen = false or a.acknowledgedAt is null)
             order by a.createdAt desc, a.id desc
            """)
    List<Alert> findByVehicle(@Param("vehicleId") long vehicleId, @Param("onlyOpen") boolean onlyOpen, Pageable pageable);

    boolean existsByVehicleIdAndTypeAndOccurredAtAfter(long vehicleId, Alert.Type type, Instant desde);

    // Activos, callados desde antes del límite y sin aviso posterior a su última lectura.
    // Tras reactivar un vehículo, el silencio y los avisos cuentan desde ese momento.
    @Query("""
            select v from Vehicle v
             where v.active = true and v.lastRecordedAt < :limite
               and (v.reactivatedAt is null or v.reactivatedAt < :limite)
               and not exists (select a.id from Alert a
                                where a.vehicleId = v.id and a.type = cl.baldovinos.flotas.alerts.Alert.Type.NO_SIGNAL
                                  and a.createdAt > v.lastRecordedAt
                                  and (v.reactivatedAt is null or a.createdAt > v.reactivatedAt))
            """)
    List<Vehicle> findSilentVehicles(@Param("limite") Instant limite);
}
