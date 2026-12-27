package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class SchemaIntegrationTest extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    DataSource dataSource;

    @Test
    void flywayCreaLasSeisTablas() {
        var tablas = jdbc.sql("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                """).query(String.class).list();

        assertThat(tablas).contains(
                "users", "vehicles", "positions", "geofences", "vehicle_inside_geofences", "alerts");
    }

    @Test
    void postgisDistingueUnPuntoDentroDeUnoFuera() {
        // Rectángulo alrededor de Providencia, Santiago. Orden: longitud latitud.
        jdbc.sql("""
                INSERT INTO geofences (name, area) VALUES ('Providencia', ST_GeomFromText(
                  'POLYGON((-70.63 -33.44, -70.60 -33.44, -70.60 -33.41, -70.63 -33.41, -70.63 -33.44))', 4326))
                """).update();

        assertThat(zonasQueContienen(-70.61, -33.42)).containsExactly("Providencia");
        assertThat(zonasQueContienen(-70.75, -33.51)).isEmpty();
    }

    @Test
    void laMigracionV7BorraLasRepetidasYLuegoLaBaseLasRechaza() {
        // Vuelve al esquema anterior a V7. PostgreSQL lo deshace al terminar el test.
        jdbc.sql("ALTER TABLE positions DROP CONSTRAINT positions_vehicle_recorded_key").update();
        jdbc.sql("CREATE INDEX ix_positions_vehicle_recorded ON positions (vehicle_id, recorded_at DESC)").update();
        long a = vehiculo("SQ-0001", "a");
        long b = vehiculo("SQ-0002", "b");
        long primera = posicion(a, "2026-12-22T14:00:00Z");
        posicion(a, "2026-12-22T14:00:00Z");
        posicion(a, "2026-12-22T14:00:00Z");
        long otraHora = posicion(a, "2026-12-22T14:00:01Z");
        long otroVehiculo = posicion(b, "2026-12-22T14:00:00Z");

        ScriptUtils.executeSqlScript(DataSourceUtils.getConnection(dataSource),
                new ClassPathResource("db/migration/V7__posiciones_sin_duplicados.sql"));

        assertThat(jdbc.sql("SELECT id FROM positions WHERE vehicle_id IN (?, ?)").param(a).param(b)
                .query(Long.class).list()).containsExactlyInAnyOrder(primera, otraHora, otroVehiculo);
        assertThatThrownBy(() -> posicion(a, "2026-12-22T14:00:00Z")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void laMigracionV8DejaComoAdministradoresALosUsuariosQueYaExistian() {
        // Vuelve al esquema anterior a V8. PostgreSQL lo deshace al terminar el test.
        jdbc.sql("ALTER TABLE users DROP COLUMN role, DROP COLUMN vehicle_id, DROP COLUMN active, "
                + "DROP COLUMN token_version").update();
        jdbc.sql("ALTER TABLE refresh_tokens DROP COLUMN token_version").update();
        jdbc.sql("DROP INDEX ix_alerts_vehicle").update();
        jdbc.sql("INSERT INTO users (email, password_hash, name) VALUES ('antes@flotas.dev', 'x', 'Antes')").update();

        ScriptUtils.executeSqlScript(DataSourceUtils.getConnection(dataSource),
                new ClassPathResource("db/migration/V8__roles.sql"));

        assertThat(jdbc.sql("SELECT role FROM users WHERE email = 'antes@flotas.dev' AND active")
                .query(String.class).single()).isEqualTo("ADMIN");
        // Desde ahora el rol es obligatorio: nadie queda como administrador por omisión.
        assertThatThrownBy(() -> jdbc.sql(
                "INSERT INTO users (email, password_hash, name) VALUES ('nuevo@flotas.dev', 'x', 'Nuevo')").update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void laMigracionV9ConservaLaHoraDeLasAlertasAnteriores() {
        // Vuelve al esquema anterior a V9. PostgreSQL lo deshace al terminar el test.
        jdbc.sql("ALTER TABLE alerts DROP COLUMN occurred_at").update(); // se lleva su índice
        jdbc.sql("ALTER TABLE vehicles DROP COLUMN reactivated_at").update();
        long id = vehiculo("SQ-0004", "d");
        jdbc.sql("""
                INSERT INTO alerts (type, vehicle_id, message, lat, lng, created_at)
                VALUES ('OVERSPEED', ?, 'x', 0, 0, '2026-12-01T10:00:00Z')
                """).param(id).update();

        ScriptUtils.executeSqlScript(DataSourceUtils.getConnection(dataSource),
                new ClassPathResource("db/migration/V9__hora_de_las_alertas.sql"));

        assertThat(jdbc.sql("SELECT occurred_at = created_at FROM alerts WHERE vehicle_id = ?").param(id)
                .query(Boolean.class).single()).isTrue();
    }

    @Test
    void unAdministradorNoPuedeTenerVehiculoAsignado() {
        long id = vehiculo("SQ-0003", "c");
        var insertar = "INSERT INTO users (email, password_hash, name, role, vehicle_id) VALUES (?, 'x', 'X', ?, ?)";

        jdbc.sql(insertar).param("conductor@flotas.dev").param("DRIVER").param(id).update();

        assertThatThrownBy(() -> jdbc.sql(insertar).param("jefe@flotas.dev").param("ADMIN").param(id).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long vehiculo(String placa, String letra) {
        return jdbc.sql("""
                INSERT INTO vehicles (plate, name, device_key_hash, speed_limit_kmh) VALUES (?, 'Prueba', ?, 60)
                RETURNING id
                """).param(placa).param(letra.repeat(64)).query(Long.class).single();
    }

    private long posicion(long vehiculo, String hora) {
        return jdbc.sql("""
                INSERT INTO positions (vehicle_id, lat, lng, speed_kmh, heading, recorded_at)
                VALUES (?, -33.44, -70.65, 10, 0, cast(? as timestamptz)) RETURNING id
                """).param(vehiculo).param(hora).query(Long.class).single();
    }

    private List<String> zonasQueContienen(double lng, double lat) {
        return jdbc.sql("""
                SELECT name FROM geofences
                WHERE ST_Contains(area, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326))
                """).param("lng", lng).param("lat", lat).query(String.class).list();
    }
}
