package fr.master.philosophers.monitor;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MonitorController {

    private final MonitorService service;

    public MonitorController(MonitorService service) {
        this.service = service;
    }

    /** Réception HTTP d'un événement (l'autre canal est Kafka, voir KafkaEventListener). */
    @PostMapping("/events")
    public void receive(@RequestBody PhilosopherEvent event) {
        service.record(event);
    }

    @GetMapping("/dashboard")
    public MonitorService.Dashboard dashboard() {
        return service.dashboard();
    }

    @GetMapping("/history")
    public List<PhilosopherEvent> history() {
        return service.recentEvents();
    }

    @GetMapping("/history/{id}")
    public List<PhilosopherEvent> history(@PathVariable("id") int id) {
        return service.history(id);
    }

    @PostMapping("/reset")
    public void reset() {
        service.reset();
    }
}
