package cl.baldovinos.flotas.telemetry;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class TelemetryServiceTest {

    @Test
    void unPlazoMenorAUnDiaNoArranca() {
        for (var plazo : new String[] {"PT0S", "P-30D", "PT23H"}) {
            assertThatThrownBy(() -> conPlazo(plazo)).isInstanceOf(IllegalStateException.class);
        }
        assertThatCode(() -> conPlazo("P1D")).doesNotThrowAnyException();
    }

    private static TelemetryService conPlazo(String plazo) {
        return new TelemetryService(null, null, null, null, Duration.parse(plazo));
    }
}
