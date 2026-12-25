package cl.baldovinos.flotas.telemetry;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PositionRepository extends JpaRepository<Position, Long> {

    Optional<Position> findByVehicleIdAndRecordedAt(long vehicleId, Instant recordedAt);

    // (recordedAt, id) es el cursor. La hora ya es única por vehículo; el id sigue porque la app lo envía.
    @Query("""
            select p from Position p
             where p.vehicleId = :vehicleId and p.recordedAt >= :from and p.recordedAt <= :to
               and p.recordedAt <= :before
               and (p.recordedAt < :before or (p.recordedAt = :before and p.id < :beforeId))
             order by p.recordedAt desc, p.id desc
            """)
    List<Position> history(@Param("vehicleId") long vehicleId, @Param("from") Instant from, @Param("to") Instant to,
            @Param("before") Instant before, @Param("beforeId") long beforeId, Pageable pageable);

    // Spring pide solo las columnas del record: para calcular viajes no hacen falta las entidades.
    List<Trips.Point> findByVehicleIdAndRecordedAtBetweenOrderByRecordedAtAsc(long vehicleId, Instant from,
            Instant to);

    @Modifying
    @Query("delete from Position p where p.recordedAt < :limite")
    int deleteOlderThan(@Param("limite") Instant limite);
}
