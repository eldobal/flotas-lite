package cl.baldovinos.flotas.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    @Test
    void unAccesoDenegadoDentroDeUnControladorDa403YNo500() throws Exception {
        MockMvcBuilders.standaloneSetup(new Denegado()).setControllerAdvice(new GlobalExceptionHandler()).build()
                .perform(get("/denegado")).andExpect(status().isForbidden());
    }

    @RestController
    static class Denegado {
        @GetMapping("/denegado")
        void denegar() {
            throw new AccessDeniedException("no");
        }
    }
}
