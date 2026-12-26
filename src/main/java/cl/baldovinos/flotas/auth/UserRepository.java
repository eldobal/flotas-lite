package cl.baldovinos.flotas.auth;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    // Sin distinguir mayúsculas: el índice de la etapa 1 también usa lower(email).
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    List<User> findAllByOrderByNameAscIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.role = cl.baldovinos.flotas.auth.Role.ADMIN and u.active order by u.id")
    List<User> lockActiveAdmins();
}
