package fr.master.philosophers.philosopher.core;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PhilosopherController {

    private final PhilosopherProperties props;
    private final PhilosopherRunner runner;
    private final LogicalClock clock;

    public PhilosopherController(PhilosopherProperties props, PhilosopherRunner runner, LogicalClock clock) {
        this.props = props;
        this.runner = runner;
        this.clock = clock;
    }

    @GetMapping("/philosopher")
    public Map<String, Object> status() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("id", props.id());
        status.put("mode", props.mode());
        status.put("state", runner.state());
        status.put("meals", runner.meals());
        status.put("clock", clock.get());
        return status;
    }

    /** Démarrage manuel (utile avec philosopher.autostart=false). */
    @PostMapping("/philosopher/start")
    public void start() {
        runner.start();
    }
}
