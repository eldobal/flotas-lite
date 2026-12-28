package cl.baldovinos.flotas.common;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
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

    @Test
    void unErrorInesperadoDa500SinRevelarElDetalle() throws Exception {
        MockMvcBuilders.standaloneSetup(new Roto()).setControllerAdvice(new GlobalExceptionHandler()).build()
                .perform(get("/roto")).andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("dato interno"))));
    }

    @RestController
    static class Roto {
        @GetMapping("/roto")
        void fallar() {
            throw new IllegalStateException("dato interno");
        }
    }
}
