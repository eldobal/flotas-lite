package cl.baldovinos.flotas.simulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DemoKeysTest {

    @Test
    void laClaveDemoDependeDeDemoPasswordYNoEsLaDeAntes() {
        var clave = DemoKeys.claveDe("clave-uno", "SIM-001");

        assertThat(clave).startsWith("demo-").isNotEqualTo("demo-sim-001");
        assertThat(clave).isEqualTo(DemoKeys.claveDe("clave-uno", "SIM-001"));
        assertThat(clave).isNotEqualTo(DemoKeys.claveDe("clave-dos", "SIM-001"));
    }

    @Test
    void sinDemoPasswordNoSeGeneraNingunaClave() {
        assertThatThrownBy(() -> DemoKeys.claveDe(" ", "SIM-001")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void unaDemoPasswordAusenteTampocoSirve() {
        assertThatThrownBy(() -> DemoKeys.claveDe(null, "SIM-001")).isInstanceOf(IllegalStateException.class);
    }
}
