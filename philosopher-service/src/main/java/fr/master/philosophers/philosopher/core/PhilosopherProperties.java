package fr.master.philosophers.philosopher.core;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "philosopher")
public record PhilosopherProperties(
        @DefaultValue("0") int id,
        @DefaultValue("5") int count,
        @DefaultValue("spoiled") String mode,
        List<String> peers,
        @DefaultValue("http://localhost:8090") String monitorUrl,
        @DefaultValue("http://localhost:8080") String supervisorUrl,
        @DefaultValue("localhost:2181") String zookeeper,
        @DefaultValue("http") String transport,
        @DefaultValue("500") int thinkMinMs,
        @DefaultValue("1500") int thinkMaxMs,
        @DefaultValue("300") int eatMinMs,
        @DefaultValue("800") int eatMaxMs,
        @DefaultValue("200") int pauseBetweenForksMs,
        @DefaultValue("0") int meals,
        @DefaultValue("true") boolean autostart,
        @DefaultValue("3000") int startDelayMs) {

    public PhilosopherProperties {
        if (peers == null || peers.isEmpty()) {
            List<String> generated = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                generated.add("http://localhost:" + (8100 + i));
            }
            peers = generated;
        }
    }

    /** Fourchette de gauche : la sienne. */
    public int fork1() {
        return id;
    }

    /** Fourchette de droite : celle du voisin. */
    public int fork2() {
        return (id + 1) % count;
    }

    /**
     * Règle d'attribution des deux fourchettes : le philosophe i a besoin de F_i et F_(i+1 mod N).
     * Le protocole à jetons est générique : n'importe quel couple de fourchettes conviendrait.
     */
    public List<Integer> forks() {
        return List.of(fork1(), fork2());
    }
}
