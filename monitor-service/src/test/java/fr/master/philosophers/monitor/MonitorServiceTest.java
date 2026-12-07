package fr.master.philosophers.monitor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MonitorServiceTest {

    private MonitorService monitor;

    @BeforeEach
    void setUp() {
        monitor = new MonitorService(2, 0);
    }

    private static PhilosopherEvent event(int p, String type, long clock, Integer... forks) {
        return new PhilosopherEvent(p, type, clock, System.currentTimeMillis(), List.of(forks));
    }

    @Test
    void detectsTwoPhilosophersEatingWithTheSameFork() {
        monitor.record(event(0, "EATING", 1, 0, 1));
        monitor.record(event(1, "EATING", 1, 1, 2));
        assertEquals(1, monitor.dashboard().violations());
    }

    @Test
    void noViolationWhenForkIsReleasedBeforeNextMeal() {
        monitor.record(event(0, "EATING", 1, 0, 1));
        monitor.record(event(0, "DONE", 2, 0, 1));
        monitor.record(event(1, "EATING", 1, 1, 2));
        assertEquals(0, monitor.dashboard().violations());
    }

    @Test
    void countsMealsAndTracksState() {
        monitor.record(event(0, "HUNGRY", 1));
        monitor.record(event(0, "EATING", 2, 0, 1));
        monitor.record(event(0, "DONE", 3, 0, 1));
        MonitorService.PhilosopherView view = monitor.dashboard().philosophers().get(0);
        assertEquals(1, view.meals());
        assertEquals("THINKING", view.state());
        assertEquals(3, view.lastClock());
    }

    @Test
    void historyIsRebuiltFromLocalLogicalClock() {
        monitor.record(event(0, "DONE", 3));
        monitor.record(event(0, "HUNGRY", 1));
        monitor.record(event(0, "EATING", 2));
        List<PhilosopherEvent> history = monitor.history(0);
        assertEquals(List.of("HUNGRY", "EATING", "DONE"), history.stream().map(PhilosopherEvent::type).toList());
    }

    @Test
    void deadlockSuspectedWhenEveryoneIsHungryAndSilent() {
        monitor.record(event(0, "HUNGRY", 1));
        assertFalse(monitor.dashboard().deadlockSuspected());
        monitor.record(event(1, "HUNGRY", 1));
        assertTrue(monitor.dashboard().deadlockSuspected());
    }
}
