package fr.master.philosophers.monitor;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consomme le topic Kafka des événements philosophes (activé avec monitor.kafka.enabled=true). */
@Component
@ConditionalOnProperty(name = "monitor.kafka.enabled", havingValue = "true")
public class KafkaEventListener {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventListener.class);

    private final MonitorService service;
    private final ObjectMapper mapper;

    public KafkaEventListener(MonitorService service, ObjectMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @KafkaListener(topics = "${monitor.kafka.topic:philosopher-events}", groupId = "monitor-group")
    public void onMessage(String json) {
        try {
            service.record(mapper.readValue(json, PhilosopherEvent.class));
        } catch (Exception e) {
            log.warn("Message Kafka illisible : {}", json, e);
        }
    }
}
