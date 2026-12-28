package cl.baldovinos.flotas.alerts;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class AlertServiceTest {

    @Test
    void unPlazoSinSenalMenorAUnMinutoNoArranca() {
        for (var plazo : new String[] {"PT0S", "PT-5M", "PT59S"}) {
            assertThatThrownBy(() -> conPlazo(plazo)).isInstanceOf(IllegalStateException.class);
        }
        assertThatCode(() -> conPlazo("PT1M")).doesNotThrowAnyException();
    }

    private static AlertService conPlazo(String plazo) {
        return new AlertService(null, null, null, null, Duration.parse(plazo));
    }
}
