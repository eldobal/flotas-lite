package cl.baldovinos.flotas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.baldovinos.flotas.auth.CurrentUser;
import cl.baldovinos.flotas.auth.Role;
import cl.baldovinos.flotas.auth.User;
import cl.baldovinos.flotas.auth.UserRequests;
import cl.baldovinos.flotas.auth.UserService;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Gestión de usuarios por el administrador y cambio de la clave propia. */
class UserIntegrationTest extends IntegrationTest {

    private static final String NUEVA = "otra-clave-de-prueba";

    @Autowired
    JdbcClient jdbc;

    @Autowired
    UserService service;

    // Correo distinto en cada test: el contador de intentos vive mientras corre la aplicación de pruebas.
    private String correo;

    @BeforeEach
    void nuevoCorreo() {
        correo = "conductor-" + UUID.randomUUID() + "@flotas.dev";
    }

    @Test
    void elAdministradorCreaUnConductorQueEntraYVeSuVehiculo() throws Exception {
        var admin = loginToken();
        long vehiculo = vehiculo();

        enviar(admin, HttpMethod.POST, "/api/users", crear(correo, NUEVA, "DRIVER", vehiculo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("DRIVER"))
                .andExpect(jsonPath("$.vehicleId").value(vehiculo))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        enviar(admin, HttpMethod.GET, "/api/users", "").andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", hasItem(correo)));

        var sesion = cuerpo(login(correo, NUEVA).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DRIVER")).andExpect(jsonPath("$.vehicleId").value(vehiculo)));
        renovar(sesion).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DRIVER")).andExpect(jsonPath("$.vehicleId").value(vehiculo));
        enviar(acceso(sesion), HttpMethod.GET, "/api/vehicles/" + vehiculo, "").andExpect(status().isOk());
    }

    @Test
    void elLoginDelAdministradorTraeSuRolYNingunVehiculo() throws Exception {
        crearUsuario();
        login(EMAIL, PASSWORD).andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.vehicleId").value(nullValue()));
    }

    @Test
    void losDatosNoValidosDan400YDicenQueCampoFalla() throws Exception {
        var admin = loginToken();
        long vehiculo = vehiculo();

        // 37 eñes son 37 caracteres pero 74 bytes: BCrypt las rechazaría.
        for (var clave : new String[] {"corta", " ".repeat(20), "a".repeat(73), "ñ".repeat(37)}) {
            enviar(admin, HttpMethod.POST, "/api/users", crear(correo, clave, "DRIVER", null))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());
        }
        enviar(admin, HttpMethod.POST, "/api/users", crear(correo, NUEVA, "ADMIN", vehiculo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.vehiculoSoloDeConductor").exists());
        enviar(admin, HttpMethod.POST, "/api/users", crear(correo, NUEVA, "JEFE", null))
                .andExpect(status().isBadRequest());
        enviar(admin, HttpMethod.POST, "/api/users", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.role").exists()).andExpect(jsonPath("$.errors.password").exists());
        // Al final: el error de la base deja inservible la transacción del test.
        enviar(admin, HttpMethod.POST, "/api/users", crear(correo, NUEVA, "DRIVER", 999_999_999L))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.vehicleId").exists());
    }

    @Test
    void unCorreoRepetidoDa409AunqueCambienLasMayusculas() throws Exception {
        enviar(loginToken(), HttpMethod.POST, "/api/users", crear(EMAIL.toUpperCase(), NUEVA, "DRIVER", null))
                .andExpect(status().isConflict());
    }

    @Test
    void reactivarUnaCuentaNoReviveSusSesiones() throws Exception {
        var admin = loginToken();
        long id = conductor();
        var sesion = cuerpo(login(correo, PASSWORD).andExpect(status().isOk()));

        enviar(admin, HttpMethod.PUT, "/api/users/" + id, editar("DRIVER", null, false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        login(correo, PASSWORD).andExpect(status().isUnauthorized());
        enviar(admin, HttpMethod.PUT, "/api/users/" + id, editar("DRIVER", null, true)).andExpect(status().isOk());

        enviar(acceso(sesion), HttpMethod.GET, "/api/vehicles", "").andExpect(status().isUnauthorized());
        renovar(sesion).andExpect(status().isUnauthorized());
        login(correo, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void elAdministradorNoPuedeQuitarseElAccesoPeroSiCambiarSuNombre() throws Exception {
        var admin = loginToken();
        var ruta = "/api/users/" + users.findByEmailIgnoreCase(EMAIL).orElseThrow().getId();

        enviar(admin, HttpMethod.PUT, ruta, editar("DRIVER", null, true)).andExpect(status().isConflict());
        enviar(admin, HttpMethod.PUT, ruta, editar("ADMIN", null, false)).andExpect(status().isConflict());
        enviar(admin, HttpMethod.PUT, ruta + "/password", "{\"password\":\"%s\"}".formatted(NUEVA))
                .andExpect(status().isConflict());
        enviar(admin, HttpMethod.PUT, ruta, editar("ADMIN", null, true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Editado"));
        enviar(admin, HttpMethod.PUT, "/api/users/999999999", editar("DRIVER", null, true))
                .andExpect(status().isNotFound());
    }

    // Sin la transacción del test: cada edición corre en la suya y confirma, como en producción.
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void dosAdministradoresNoPuedenQuitarseElRolALaVez() throws Exception {
        var uno = users.save(new User("uno-" + correo, "x", "Uno", Role.ADMIN));
        var dos = users.save(new User("dos-" + correo, "x", "Dos", Role.ADMIN));
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var salida = new CyclicBarrier(2);
            var a = hilos.submit(degradar(salida, uno, dos));
            var b = hilos.submit(degradar(salida, dos, uno));

            assertThat(a.get() ^ b.get()).as("solo uno lo consigue").isTrue();
        } finally {
            users.deleteAllById(List.of(uno.getId(), dos.getId()));
        }
    }

    @Test
    void quienYaNoEsAdministradorNoEdita() {
        long id = conductor();
        assertThatThrownBy(() -> service.update(new CurrentUser(id, Role.ADMIN, null), id,
                new UserRequests.Update("X", Role.ADMIN, null, true))).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void restablecerLaClaveCierraLasSesionesYQuitaElBloqueo() throws Exception {
        var admin = loginToken();
        long id = conductor();
        var sesion = cuerpo(login(correo, PASSWORD).andExpect(status().isOk()));
        for (int i = 0; i < 5; i++) {
            login(correo, "mala").andExpect(status().isUnauthorized());
        }
        login(correo, PASSWORD).andExpect(status().isTooManyRequests());

        enviar(admin, HttpMethod.PUT, "/api/users/" + id + "/password", "{\"password\":\"%s\"}".formatted(NUEVA))
                .andExpect(status().isNoContent());

        enviar(acceso(sesion), HttpMethod.GET, "/api/vehicles", "").andExpect(status().isUnauthorized());
        renovar(sesion).andExpect(status().isUnauthorized());
        login(correo, NUEVA).andExpect(status().isOk());
    }

    @Test
    void elConductorCambiaSuPropiaClaveSoloSiSabeLaActual() throws Exception {
        conductor();
        var token = acceso(cuerpo(login(correo, PASSWORD).andExpect(status().isOk())));

        cambiarClave(token, "equivocada", NUEVA).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").exists());
        cambiarClave(token, PASSWORD, "corta").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").exists());
        cambiarClave(token, PASSWORD, NUEVA).andExpect(status().isNoContent());

        enviar(token, HttpMethod.GET, "/api/vehicles", "").andExpect(status().isUnauthorized());
        login(correo, PASSWORD).andExpect(status().isUnauthorized());
        login(correo, NUEVA).andExpect(status().isOk());
    }

    @Test
    void conUnTokenNoSePuedeAdivinarLaClave() throws Exception {
        conductor();
        var token = acceso(cuerpo(login(correo, PASSWORD).andExpect(status().isOk())));
        for (int i = 0; i < 5; i++) {
            cambiarClave(token, "mala", NUEVA).andExpect(status().isBadRequest());
        }
        cambiarClave(token, PASSWORD, NUEVA).andExpect(status().isTooManyRequests());
    }

    private Callable<Boolean> degradar(CyclicBarrier salida, User actor, User otro) {
        return () -> {
            salida.await();
            try {
                service.update(new CurrentUser(actor.getId(), Role.ADMIN, null), otro.getId(),
                        new UserRequests.Update("X", Role.DRIVER, null, true));
                return true;
            } catch (AccessDeniedException e) {
                return false;
            }
        };
    }

    private long conductor() {
        return users.saveAndFlush(new User(correo, encoder.encode(PASSWORD), "Conductor", Role.DRIVER)).getId();
    }

    private long vehiculo() {
        return jdbc.sql("""
                INSERT INTO vehicles (plate, name, device_key_hash, speed_limit_kmh) VALUES ('US-0001', 'Prueba', ?, 60)
                RETURNING id
                """).param("c".repeat(64)).query(Long.class).single();
    }

    private static String crear(String correo, String clave, String rol, Long vehiculo) {
        return "{\"email\":\"%s\",\"name\":\"Nuevo\",\"password\":\"%s\",\"role\":\"%s\",\"vehicleId\":%s}"
                .formatted(correo, clave, rol, vehiculo);
    }

    private static String editar(String rol, Long vehiculo, boolean activo) {
        return "{\"name\":\"Editado\",\"role\":\"%s\",\"vehicleId\":%s,\"active\":%s}".formatted(rol, vehiculo, activo);
    }

    private ResultActions cambiarClave(String token, String actual, String nueva) throws Exception {
        return enviar(token, HttpMethod.PUT, "/api/auth/password",
                "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(actual, nueva));
    }

    private ResultActions enviar(String token, HttpMethod metodo, String ruta, String json) throws Exception {
        return mvc.perform(request(metodo, ruta).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions login(String email, String clave) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(email, clave)));
    }

    private ResultActions renovar(String sesion) throws Exception {
        return mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(JsonPath.<String>read(sesion, "$.refreshToken"))));
    }

    private static String acceso(String sesion) {
        return JsonPath.read(sesion, "$.accessToken");
    }

    private static String cuerpo(ResultActions respuesta) throws Exception {
        return respuesta.andReturn().getResponse().getContentAsString();
    }
}
