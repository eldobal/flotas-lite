package cl.baldovinos.flotas.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Crea el primer administrador al arrancar, solo si no existe ninguno. Nunca cambia una cuenta existente. */
@Component
@Order(0) // antes que el usuario demo, que también es administrador
class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);
    private static final int CLAVE_MINIMA = 12;

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final AdminProperties admin;

    AdminSeeder(UserRepository users, PasswordEncoder passwords, AdminProperties admin) {
        this.users = users;
        this.passwords = passwords;
        this.admin = admin;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        if (admin.email().isBlank()) {
            log.warn("No hay ningún administrador: define ADMIN_EMAIL y ADMIN_PASSWORD para crear el primero");
            return;
        }
        if (admin.password().strip().length() < CLAVE_MINIMA) {
            throw new IllegalStateException("ADMIN_PASSWORD debe tener al menos " + CLAVE_MINIMA + " caracteres");
        }
        users.save(new User(admin.email(), passwords.encode(admin.password()), "Administrador", Role.ADMIN));
        log.info("Primer administrador creado");
    }
}
