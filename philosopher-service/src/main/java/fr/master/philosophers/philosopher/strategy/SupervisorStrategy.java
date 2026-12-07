package fr.master.philosophers.philosopher.strategy;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import fr.master.philosophers.philosopher.core.ForkStrategy;
import fr.master.philosophers.philosopher.core.Http;
import fr.master.philosophers.philosopher.core.PhilosopherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Parties 2 et 3.1/3.2 : le philosophe passe par le superviseur central.
 * <ul>
 *   <li>supervisor-naive  : « libre ? » puis « prends » pour F_i, pause, puis idem pour F_(i+1) ;</li>
 *   <li>supervisor-nolock : demande les deux fourchettes d'un coup, serveur SANS verrou ;</li>
 *   <li>supervisor-lock   : demande les deux fourchettes d'un coup, serveur AVEC verrou.</li>
 * </ul>
 */
@Component
@ConditionalOnExpression("'${philosopher.mode:spoiled}'.startsWith('supervisor')")
public class SupervisorStrategy implements ForkStrategy {

    private static final Logger log = LoggerFactory.getLogger(SupervisorStrategy.class);

    private final PhilosopherProperties props;
    private final RestClient http = Http.client(500, 2000);

    public SupervisorStrategy(PhilosopherProperties props) {
        this.props = props;
    }

    @Override
    public void acquire() throws InterruptedException {
        switch (props.mode()) {
            case "supervisor-naive" -> {
                takeOne(props.fork1());
                // Fenêtre pendant laquelle les voisins prennent leur première fourchette : interblocage possible
                Thread.sleep(props.pauseBetweenForksMs());
                takeOne(props.fork2());
            }
            case "supervisor-lock" -> takeBoth("acquire");
            default -> takeBoth("acquire-nolock");
        }
    }

    @Override
    public void release() {
        try {
            if ("supervisor-naive".equals(props.mode())) {
                releaseOne(props.fork2());
                releaseOne(props.fork1());
            } else {
                http.post().uri(props.supervisorUrl() + "/forks/release-both?philosopher={p}&first={a}&second={b}",
                        props.id(), props.fork1(), props.fork2()).retrieve().toBodilessEntity();
            }
        } catch (RestClientException e) {
            log.warn("[P{}] restitution des fourchettes impossible : {}", props.id(), e.toString());
        }
    }

    @Override
    public List<Integer> forks() {
        return props.forks();
    }

    private void takeOne(int fork) throws InterruptedException {
        while (true) {
            try {
                Boolean free = http.get().uri(props.supervisorUrl() + "/forks/{f}/available", fork)
                        .retrieve().body(Boolean.class);
                if (Boolean.TRUE.equals(free)) {
                    Boolean granted = http.post()
                            .uri(props.supervisorUrl() + "/forks/{f}/take?philosopher={p}", fork, props.id())
                            .retrieve().body(Boolean.class);
                    if (Boolean.TRUE.equals(granted)) {
                        return;
                    }
                }
            } catch (RestClientException e) {
                log.warn("[P{}] superviseur injoignable : {}", props.id(), e.toString());
            }
            backoff();
        }
    }

    private void releaseOne(int fork) {
        http.post().uri(props.supervisorUrl() + "/forks/{f}/release?philosopher={p}", fork, props.id())
                .retrieve().toBodilessEntity();
    }

    private void takeBoth(String endpoint) throws InterruptedException {
        while (true) {
            try {
                Boolean granted = http.post()
                        .uri(props.supervisorUrl() + "/forks/" + endpoint + "?philosopher={p}&first={a}&second={b}",
                                props.id(), props.fork1(), props.fork2())
                        .retrieve().body(Boolean.class);
                if (Boolean.TRUE.equals(granted)) {
                    return;
                }
            } catch (RestClientException e) {
                log.warn("[P{}] superviseur injoignable : {}", props.id(), e.toString());
            }
            backoff();
        }
    }

    /** Attente aléatoire avant de redemander (évite que tout le monde réessaie au même instant). */
    private static void backoff() throws InterruptedException {
        Thread.sleep(ThreadLocalRandom.current().nextLong(50, 150));
    }
}
