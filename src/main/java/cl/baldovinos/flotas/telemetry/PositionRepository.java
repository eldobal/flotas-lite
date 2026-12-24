package cl.baldovinos.flotas.telemetry;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PositionRepository extends JpaRepository<Position, Long> {

    List<Position> findByVehicleIdOrderByRecordedAtDesc(long vehicleId, Pageable pageable);

    @Modifying
    @Query("delete from Position p where p.recordedAt < :limite")
    int deleteOlderThan(@Param("limite") Instant limite);
}
