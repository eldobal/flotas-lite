package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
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
