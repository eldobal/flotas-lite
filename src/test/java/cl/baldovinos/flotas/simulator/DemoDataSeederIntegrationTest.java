package cl.baldovinos.flotas.simulator;

import static org.assertj.core.api.Assertions.assertThat;

import cl.baldovinos.flotas.IntegrationTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/**
 * Perfil demo: el seeder crea datos reales que quedan en la base compartida. Por eso la clase los borra al terminar,
 * y el reloj del simulador queda apagado para que no escriba mientras corren las otras pruebas.
 */
@ActiveProfiles("demo")
@TestPropertySource(properties = {"app.simulator.enabled=false", "app.demo.password=clave-de-prueba-123"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DemoDataSeederIntegrationTest extends IntegrationTest {

    @Autowired
    DemoDataSeeder seeder;

    @Autowired
    RouteSimulator simulador;

    @Autowired
    JdbcClient jdbc;

    @Test
    void elSeederCreaLosDatosUnaSolaVezAunqueSeCorraDeNuevo() {
        seeder.run(null);

        assertThat(jdbc.sql("select count(*) from vehicles where plate like 'SIM-%'").query(Long.class).single())
                .isEqualTo(3);
        assertThat(jdbc.sql("select count(*) from geofences").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void elSeederReescribeLaClaveDeUnVehiculoQueYaExiste() {
        jdbc.sql("update vehicles set device_key_hash = repeat('0', 64) where plate = 'SIM-001'").update();

        seeder.run(null);

        assertThat(jdbc.sql("select device_key_hash from vehicles where plate = 'SIM-001'").query(String.class).single())
                .isEqualTo(cl.baldovinos.flotas.common.RandomKeys.hash(
                        DemoKeys.claveDe("clave-de-prueba-123", "SIM-001")));
    }

    @Test
    void unTickGuardaUnaPosicionPorVehiculoSimulado() {
        simulador.tick();

        assertThat(jdbc.sql("""
                select count(*) from positions p join vehicles v on v.id = p.vehicle_id
                 where v.plate like 'SIM-%'
                """).query(Long.class).single()).isEqualTo(3);
    }

    @AfterAll
    void borrarLosDatosDeLaDemo() {
        jdbc.sql("""
                delete from alerts where vehicle_id in (select id from vehicles where plate like 'SIM-%')
                """).update();
        jdbc.sql("""
                delete from vehicle_inside_geofences
                 where vehicle_id in (select id from vehicles where plate like 'SIM-%')
                    or geofence_id in (select id from geofences where name like 'Centro de distribución%'
                                                                   or name like 'Parque O''Higgins%')
                """).update();
        jdbc.sql("delete from positions where vehicle_id in (select id from vehicles where plate like 'SIM-%')")
                .update();
        jdbc.sql("delete from vehicles where plate like 'SIM-%'").update();
        jdbc.sql("""
                delete from geofences where name like 'Centro de distribución%'
                                         or name like 'Parque O''Higgins%'
                """).update();
        jdbc.sql("delete from refresh_tokens where user_id in (select id from users where email = 'demo@flotas.dev')")
                .update();
        jdbc.sql("delete from users where email = 'demo@flotas.dev'").update();
    }
}
