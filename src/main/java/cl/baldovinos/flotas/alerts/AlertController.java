package cl.baldovinos.flotas.alerts;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/alerts")
class AlertController {

    private final AlertService service;

    AlertController(AlertService service) {
        this.service = service;
    }

    /** Con open=true, solo las que nadie ha reconocido. */
    @GetMapping
    List<AlertResponse> list(@RequestParam(defaultValue = "false") boolean open,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return service.list(open, limit);
    }

    @PostMapping("/{id}/acknowledge")
    AlertResponse acknowledge(@PathVariable long id) {
        return service.acknowledge(id);
    }
}
