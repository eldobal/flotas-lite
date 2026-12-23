package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class SchemaIntegrationTest extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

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

    private List<String> zonasQueContienen(double lng, double lat) {
        return jdbc.sql("""
                SELECT name FROM geofences
                WHERE ST_Contains(area, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326))
                """).param("lng", lng).param("lat", lat).query(String.class).list();
    }
}
