package fr.master.philosophers.philosopher.core;

import java.util.List;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Envoie HUNGRY / EATING / DONE au moniteur, estampillés par l'horloge logique locale.
 * Canal HTTP (par défaut) ou Kafka (philosopher.transport=kafka).
 * L'envoi est synchrone : DONE arrive donc au moniteur avant que les fourchettes soient rendues.
 */
@Component
public class MonitorEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(MonitorEventPublisher.class);
    public static final String TOPIC = "philosopher-events";

    private final PhilosopherProperties props;
    private final LogicalClock clock;
    private final ObjectMapper mapper;
    private final ObjectProvider<KafkaTemplate<String, String>> kafka;
    private final RestClient http = Http.client(500, 2000);

    public MonitorEventPublisher(PhilosopherProperties props, LogicalClock clock, ObjectMapper mapper,
                                 ObjectProvider<KafkaTemplate<String, String>> kafka) {
        this.props = props;
        this.clock = clock;
        this.mapper = mapper;
        this.kafka = kafka;
    }

    @Override
    public void publish(String type, List<Integer> forks) {
        PhilosopherEvent event = new PhilosopherEvent(props.id(), type, clock.tick(),
                System.currentTimeMillis(), forks);
        log.info("[P{}] {} (horloge={}, fourchettes={})", props.id(), type, event.clock(), forks);
        try {
            if ("kafka".equalsIgnoreCase(props.transport())) {
                kafka.getObject()
                        .send(TOPIC, String.valueOf(props.id()), mapper.writeValueAsString(event))
                        .get(5, TimeUnit.SECONDS);
            } else {
                http.post().uri(props.monitorUrl() + "/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(event)
                        .retrieve()
                        .toBodilessEntity();
            }
        } catch (Exception e) {
            // Le moniteur est un outil d'observation : sa panne ne doit pas arrêter le philosophe.
            log.warn("[P{}] événement {} non transmis au moniteur : {}", props.id(), type, e.toString());
        }
    }
}
