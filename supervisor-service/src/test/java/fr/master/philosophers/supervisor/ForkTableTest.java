package fr.master.philosophers.supervisor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;

import org.junit.jupiter.api.Test;

class ForkTableTest {

    @Test
    void takeThenReleaseOneFork() {
        ForkTable table = new ForkTable(5, 0);
        assertTrue(table.isAvailable(0));
        assertTrue(table.take(0, 1));
        assertFalse(table.isAvailable(0));
        assertFalse(table.take(0, 2));
        table.release(0, 2);                 // un autre philosophe ne peut pas la libérer
        assertFalse(table.isAvailable(0));
        table.release(0, 1);
        assertTrue(table.isAvailable(0));
    }

    @Test
    void acquireBothIsRefusedIfOneForkIsTaken() {
        ForkTable table = new ForkTable(5, 0);
        assertTrue(table.take(1, 0));
        assertFalse(table.acquireBoth(1, 0, 1));
        assertTrue(table.isAvailable(0));   // rien n'a été réservé à moitié
    }

    /** Deux philosophes voisins (P0 : F0,F1 et P1 : F1,F2) demandent exactement en même temps. */
    private int successfulAcquisitions(IntPredicate attempt) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        Thread[] threads = new Thread[2];
        for (int p = 0; p < 2; p++) {
            final int philosopher = p;
            threads[p] = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                if (attempt.test(philosopher)) {
                    successes.incrementAndGet();
                }
            });
            threads[p].start();
        }
        start.countDown();
        for (Thread t : threads) {
            t.join();
        }
        return successes.get();
    }

    @Test
    void withoutLockTwoNeighboursCanGetTheSameFork() throws Exception {
        ForkTable table = new ForkTable(5, 100);
        int successes = successfulAcquisitions(p -> table.acquireBothNoLock(p, p, p + 1));
        assertEquals(2, successes, "sans verrou, les deux demandes réussissent");
        assertEquals(1, table.violations(), "... et la fourchette F1 est attribuée deux fois");
    }

    @Test
    void withLockExactlyOneNeighbourWins() throws Exception {
        ForkTable table = new ForkTable(5, 100);
        int successes = successfulAcquisitions(p -> table.acquireBoth(p, p, p + 1));
        assertEquals(1, successes);
        assertEquals(0, table.violations());
    }

    @Test
    void lockedVersionNeverGivesAForkToTwoPhilosophersUnderLoad() throws Exception {
        int n = 5;
        ForkTable table = new ForkTable(n, 0);
        AtomicInteger[] users = new AtomicInteger[n];
        for (int i = 0; i < n; i++) {
            users[i] = new AtomicInteger();
        }
        AtomicInteger errors = new AtomicInteger();
        Thread[] threads = new Thread[n];
        for (int p = 0; p < n; p++) {
            final int philosopher = p;
            final int first = p;
            final int second = (p + 1) % n;
            threads[p] = new Thread(() -> {
                for (int round = 0; round < 2000; round++) {
                    if (table.acquireBoth(philosopher, first, second)) {
                        if (users[first].incrementAndGet() > 1 || users[second].incrementAndGet() > 1) {
                            errors.incrementAndGet();
                        }
                        users[first].decrementAndGet();
                        users[second].decrementAndGet();
                        table.releaseBoth(philosopher, first, second);
                    }
                }
            });
            threads[p].start();
        }
        for (Thread t : threads) {
            t.join();
        }
        assertEquals(0, errors.get());
    }
}
