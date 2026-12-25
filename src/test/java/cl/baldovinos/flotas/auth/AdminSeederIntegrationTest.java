package cl.baldovinos.flotas.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AdminSeederIntegrationTest extends IntegrationTest {

    private static final String ADMIN = "jefe@flotas.dev";
    private static final String CLAVE = "clave-larga-de-prueba";

    @Test
    void creaElPrimerAdministradorYPuedeIniciarSesion() throws Exception {
        arrancarCon(ADMIN, CLAVE);

        assertThat(users.findByEmailIgnoreCase(ADMIN).orElseThrow().getRole()).isEqualTo(Role.ADMIN);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(ADMIN, CLAVE))).andExpect(status().isOk());
    }

    @Test
    void siYaHayUnAdministradorNoCreaOtro() {
        crearUsuario();

        arrancarCon(ADMIN, CLAVE);

        assertThat(users.findByEmailIgnoreCase(ADMIN)).isEmpty();
    }

    @Test
    void unConductorNoCuentaComoAdministrador() {
        users.save(new User("conductor@flotas.dev", "x", "Conductor", Role.DRIVER));

        arrancarCon(ADMIN, CLAVE);

        assertThat(users.findByEmailIgnoreCase(ADMIN)).isPresent();
    }

    @Test
    void sinCorreoNoCreaNadaYConClaveCortaNoArranca() {
        arrancarCon("", "");
        assertThat(users.existsByRole(Role.ADMIN)).isFalse();

        assertThatThrownBy(() -> arrancarCon(ADMIN, "corta")).isInstanceOf(IllegalStateException.class);
    }

    private void arrancarCon(String correo, String clave) {
        new AdminSeeder(users, encoder, new AdminProperties(correo, clave)).run(null);
    }
}
