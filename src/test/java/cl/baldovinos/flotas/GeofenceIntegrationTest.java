package cl.baldovinos.flotas;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class GeofenceIntegrationTest extends IntegrationTest {

    private static final String CUADRADO = "[[[-70.7,-33.5],[-70.6,-33.5],[-70.6,-33.4],[-70.7,-33.4],[-70.7,-33.5]]]";

    private String token;

    @BeforeEach
    void iniciarSesion() throws Exception {
        token = loginToken();
    }

    @Test
    void crearLeerEditarYDesactivar() throws Exception {
        var body = crear(CUADRADO).andExpect(status().isCreated())
                .andExpect(jsonPath("$.alertOnEnter").value(true))
                .andExpect(jsonPath("$.area.type").value("Polygon"))
                .andExpect(jsonPath("$.area.coordinates[0][0][0]").value(-70.7))
                .andExpect(jsonPath("$.area.coordinates[0][0][1]").value(-33.5))
                .andReturn().getResponse().getContentAsString();
        var url = "/api/geofences/" + JsonPath.<Integer>read(body, "$.id");

        enviar(put(url), """
                {"name":"Patio","area":{"type":"Polygon","coordinates":%s},
                 "alertOnEnter":false,"alertOnExit":true,"active":true}
                """.formatted(CUADRADO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Patio"))
                .andExpect(jsonPath("$.alertOnEnter").value(false));

        mvc.perform(conToken(delete(url))).andExpect(status().isNoContent());
        mvc.perform(conToken(get(url))).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(conToken(get("/api/geofences"))).andExpect(jsonPath("$[0].name").value("Patio"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[]",
            "null",
            "[null]",
            "[[[-70.7,-33.5],null,[-70.6,-33.4],[-70.7,-33.5]]]", // un punto vacío
            "[[[-70.7,-33.5],[-70.6],[-70.6,-33.4],[-70.7,-33.5]]]", // un punto sin latitud
            "[[[-190,-33.5],[-70.6,-33.5],[-70.6,-33.4],[-190,-33.5]]]", // longitud fuera de rango
            "[[[-70.7,-33.5],[-70.6,-33.5],[-70.7,-33.5]]]", // pocos puntos
            "[[[-70.7,-33.5],[-70.6,-33.5],[-70.6,-33.4],[-70.7,-33.4]]]", // sin cerrar
            "[[[-33.5,-70.7],[-33.5,-190],[-33.4,-70.6],[-33.5,-70.7]]]", // fuera de rango
            "[[[-70.7,null],[-70.6,-33.5],[-70.6,-33.4],[-70.7,null]]]",
            "[[[-70.7,-33.5],[-70.6,-33.4],[-70.6,-33.5],[-70.7,-33.4],[-70.7,-33.5]]]", // lados cruzados
            "[[[-70.7,-33.5],[-70.6,-33.5],[-70.5,-33.5],[-70.7,-33.5]]]" // una línea, sin área
    })
    void unPoligonoNoValidoDa400(String coordenadas) throws Exception {
        crear(coordenadas).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.area").exists());
    }

    @Test
    void sinNombreOSinAreaDa400() throws Exception {
        enviar(post("/api/geofences"), "{\"name\":\" \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.area").exists());
    }

    @Test
    void sinTokenDa401YSiNoExisteDa404() throws Exception {
        mvc.perform(get("/api/geofences")).andExpect(status().isUnauthorized());
        mvc.perform(conToken(get("/api/geofences/999999"))).andExpect(status().isNotFound());
        mvc.perform(conToken(delete("/api/geofences/999999"))).andExpect(status().isNotFound());
    }

    private ResultActions crear(String coordenadas) throws Exception {
        return enviar(post("/api/geofences"),
                "{\"name\":\"Bodega\",\"area\":{\"type\":\"Polygon\",\"coordinates\":%s}}".formatted(coordenadas));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(conToken(request).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    @Test
    void editarPuedeDesactivarYSiNoExisteDa404() throws Exception {
        var body = crear(CUADRADO).andReturn().getResponse().getContentAsString();
        var url = "/api/geofences/" + JsonPath.<Integer>read(body, "$.id");
        var inactiva = """
                {"name":"Patio","area":{"type":"Polygon","coordinates":%s},
                 "alertOnEnter":true,"alertOnExit":true,"active":false}
                """.formatted(CUADRADO);

        enviar(put(url), inactiva).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        enviar(put("/api/geofences/999999"), inactiva).andExpect(status().isNotFound());
    }
}
