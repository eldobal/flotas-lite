package cl.baldovinos.flotas.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    // Sin distinguir mayúsculas: el índice de la etapa 1 también usa lower(email).
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);
}
