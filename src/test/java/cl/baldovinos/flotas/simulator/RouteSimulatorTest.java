package cl.baldovinos.flotas.simulator;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cl.baldovinos.flotas.common.InvalidDeviceKeyException;
import cl.baldovinos.flotas.telemetry.TelemetryService;
import org.junit.jupiter.api.Test;

class RouteSimulatorTest {

    private final TelemetryService telemetria = mock(TelemetryService.class);

    @Test
    void soloSeMueveSiEstaEncendido() {
        new RouteSimulator(telemetria, false, 2000, "clave").programado();
        verifyNoInteractions(telemetria);

        new RouteSimulator(telemetria, true, 2000, "clave").programado();
        verify(telemetria, times(3)).ingest(any(), any());
    }

    @Test
    void unaClaveRechazadaNoDetieneALosDemasVehiculos() {
        when(telemetria.ingest(any(), any())).thenThrow(new InvalidDeviceKeyException());
        var simulador = new RouteSimulator(telemetria, true, 2000, "clave");

        assertThatCode(simulador::tick).doesNotThrowAnyException();
        verify(telemetria, times(3)).ingest(any(), any());
    }
}
