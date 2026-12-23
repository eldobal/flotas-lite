package cl.baldovinos.flotas.telemetry;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PositionRepository extends JpaRepository<Position, Long> {

    List<Position> findByVehicleIdOrderByRecordedAtDesc(long vehicleId, Pageable pageable);
}
