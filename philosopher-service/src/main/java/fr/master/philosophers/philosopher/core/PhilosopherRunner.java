package fr.master.philosophers.philosopher.core;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Boucle de vie du philosophe : penser -> avoir faim -> manger -> penser ... */
@Component
public class PhilosopherRunner {

    private static final Logger log = LoggerFactory.getLogger(PhilosopherRunner.class);

    private final PhilosopherProperties props;
    private final ForkStrategy strategy;
    private final EventPublisher publisher;

    private final AtomicInteger meals = new AtomicInteger();
    private volatile String state = "NOT_STARTED";
    private volatile boolean running;
    private Thread thread;

    public PhilosopherRunner(PhilosopherProperties props, ForkStrategy strategy, EventPublisher publisher) {
        this.props = props;
        this.strategy = strategy;
        this.publisher = publisher;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (props.autostart()) {
            start();
        }
    }

    public synchronized void start() {
        if (thread != null && thread.isAlive()) {
            return;
        }
        running = true;
        thread = new Thread(this::loop, "philosopher-" + props.id());
        thread.setDaemon(true);
        thread.start();
    }

    @PreDestroy
    public void stop() {
        running = false;
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void loop() {
        try {
            Thread.sleep(props.startDelayMs()); // laisse le temps aux autres services de démarrer
            while (running && (props.meals() == 0 || meals.get() < props.meals())) {
                state = "THINKING";
                sleepBetween(props.thinkMinMs(), props.thinkMaxMs());

                state = "HUNGRY";
                publisher.publish("HUNGRY", strategy.forks());
                strategy.acquire();

                state = "EATING";
                publisher.publish("EATING", strategy.forks());
                sleepBetween(props.eatMinMs(), props.eatMaxMs());

                publisher.publish("DONE", strategy.forks()); // avant de rendre les fourchettes
                strategy.release();
                meals.incrementAndGet();
            }
            state = "FINISHED";
            log.info("[P{}] a terminé ses {} repas, il se retire.", props.id(), meals.get());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            state = "STOPPED";
        } catch (RuntimeException e) {
            state = "FAILED";
            log.error("[P{}] arrêt sur erreur", props.id(), e);
        }
    }

    private static void sleepBetween(int minMs, int maxMs) throws InterruptedException {
        long duration = minMs >= maxMs ? minMs : ThreadLocalRandom.current().nextLong(minMs, maxMs + 1L);
        Thread.sleep(duration);
    }

    public String state() {
        return state;
    }

    public int meals() {
        return meals.get();
    }
}
