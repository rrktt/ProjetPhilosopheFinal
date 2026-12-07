package fr.master.philosophers.monitor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reçoit les événements des philosophes, reconstruit l'historique de chacun grâce à son horloge
 * logique locale et détecte deux anomalies :
 * <ul>
 *   <li>violation d'exclusion mutuelle : une fourchette est utilisée par deux philosophes en même temps ;</li>
 *   <li>interblocage probable : tous les philosophes ont faim et plus rien ne se passe.</li>
 * </ul>
 */
public class MonitorService {

    public record PhilosopherView(int id, String state, int meals, long lastClock) {
    }

    public record Dashboard(List<PhilosopherView> philosophers, int violations,
                            boolean deadlockSuspected, int totalEvents) {
    }

    private static final int MAX_ARRIVAL_HISTORY = 1000;

    private final int expectedPhilosophers;
    private final long deadlockAfterMs;

    private final Map<Integer, List<PhilosopherEvent>> perPhilosopher = new TreeMap<>();
    private final Deque<PhilosopherEvent> arrivalOrder = new ArrayDeque<>();
    private final Map<Integer, Integer> forkOwner = new HashMap<>();
    private final Map<Integer, Integer> meals = new HashMap<>();
    private final Map<Integer, String> states = new TreeMap<>();
    private int violations;
    private int totalEvents;
    private long lastEventAt = System.currentTimeMillis();

    public MonitorService(int expectedPhilosophers, long deadlockAfterMs) {
        this.expectedPhilosophers = expectedPhilosophers;
        this.deadlockAfterMs = deadlockAfterMs;
    }

    public synchronized void record(PhilosopherEvent e) {
        perPhilosopher.computeIfAbsent(e.philosopher(), k -> new ArrayList<>()).add(e);
        arrivalOrder.addLast(e);
        if (arrivalOrder.size() > MAX_ARRIVAL_HISTORY) {
            arrivalOrder.removeFirst();
        }
        totalEvents++;
        lastEventAt = System.currentTimeMillis();
        List<Integer> forks = e.forks() == null ? List.of() : e.forks();

        switch (e.type()) {
            case "HUNGRY" -> states.put(e.philosopher(), "HUNGRY");
            case "EATING" -> {
                states.put(e.philosopher(), "EATING");
                for (int fork : forks) {
                    Integer previous = forkOwner.put(fork, e.philosopher());
                    if (previous != null && previous != e.philosopher()) {
                        violations++;
                    }
                }
            }
            case "DONE" -> {
                states.put(e.philosopher(), "THINKING");
                meals.merge(e.philosopher(), 1, Integer::sum);
                for (int fork : forks) {
                    forkOwner.remove(fork, e.philosopher());
                }
            }
            default -> { /* type inconnu : ignoré */ }
        }
    }

    public synchronized Dashboard dashboard() {
        List<PhilosopherView> views = new ArrayList<>();
        for (Map.Entry<Integer, String> s : states.entrySet()) {
            List<PhilosopherEvent> events = perPhilosopher.get(s.getKey());
            long lastClock = events.get(events.size() - 1).clock();
            views.add(new PhilosopherView(s.getKey(), s.getValue(), meals.getOrDefault(s.getKey(), 0), lastClock));
        }
        boolean allHungry = states.size() >= expectedPhilosophers
                && states.values().stream().allMatch("HUNGRY"::equals);
        boolean silent = System.currentTimeMillis() - lastEventAt >= deadlockAfterMs;
        return new Dashboard(views, violations, allHungry && silent, totalEvents);
    }

    /** Historique reconstruit d'un philosophe, trié par horloge logique locale. */
    public synchronized List<PhilosopherEvent> history(int philosopher) {
        List<PhilosopherEvent> copy = new ArrayList<>(perPhilosopher.getOrDefault(philosopher, List.of()));
        copy.sort(Comparator.comparingLong(PhilosopherEvent::clock));
        return copy;
    }

    /** Les derniers événements dans leur ordre d'arrivée au moniteur. */
    public synchronized List<PhilosopherEvent> recentEvents() {
        return new ArrayList<>(arrivalOrder);
    }

    public synchronized void reset() {
        perPhilosopher.clear();
        arrivalOrder.clear();
        forkOwner.clear();
        meals.clear();
        states.clear();
        violations = 0;
        totalEvents = 0;
        lastEventAt = System.currentTimeMillis();
    }
}
