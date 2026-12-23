package cl.baldovinos.flotas.alerts;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertRepository extends JpaRepository<Alert, Long> {

    List<Alert> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    List<Alert> findByAcknowledgedAtIsNullOrderByCreatedAtDescIdDesc(Pageable pageable);
}
