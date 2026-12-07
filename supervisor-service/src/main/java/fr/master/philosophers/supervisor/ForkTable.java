package fr.master.philosophers.supervisor;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Etat partagé des fourchettes. owner[i] = identifiant du philosophe qui tient la fourchette i, -1 si libre.
 *
 * Trois niveaux, correspondant aux parties 2 et 3 du sujet :
 * <ol>
 *   <li>take / release : version naïve, une fourchette à la fois (partie 2) ;</li>
 *   <li>acquireBothNoLock : les deux fourchettes d'un coup mais SANS verrou : le test « libres ? » et la
 *       réservation ne sont pas atomiques, donc deux threads peuvent obtenir la même fourchette (3.1) ;</li>
 *   <li>acquireBoth : même chose protégée par un verrou : section critique atomique (3.2).</li>
 * </ol>
 * Le délai raceDelayMs est volontairement inséré entre le test et la réservation pour rendre la
 * situation de compétition (race condition) reproductible.
 */
public class ForkTable {

    private static final int FREE = -1;

    private final AtomicIntegerArray owner;
    private final long raceDelayMs;
    private final ReentrantLock lock = new ReentrantLock();
    private final AtomicInteger violations = new AtomicInteger();

    public ForkTable(int forks, long raceDelayMs) {
        this.owner = new AtomicIntegerArray(forks);
        this.raceDelayMs = raceDelayMs;
        reset();
    }

    // ---- Partie 2 : version naïve, une fourchette à la fois ----

    public boolean isAvailable(int fork) {
        return owner.get(fork) == FREE;
    }

    /** Naïf : le test et l'affectation ne sont pas atomiques. */
    public boolean take(int fork, int philosopher) {
        if (owner.get(fork) == FREE) {
            owner.set(fork, philosopher);
            return true;
        }
        return false;
    }

    public void release(int fork, int philosopher) {
        owner.compareAndSet(fork, philosopher, FREE);
    }

    // ---- Partie 3.1 : les deux fourchettes, sans verrou ----

    public boolean acquireBothNoLock(int philosopher, int first, int second) {
        if (owner.get(first) == FREE && owner.get(second) == FREE) {
            pause();
            if (owner.get(first) != FREE || owner.get(second) != FREE) {
                violations.incrementAndGet(); // une fourchette est attribuée deux fois !
            }
            owner.set(first, philosopher);
            owner.set(second, philosopher);
            return true;
        }
        return false;
    }

    // ---- Partie 3.2 : les deux fourchettes, avec verrou ----

    public boolean acquireBoth(int philosopher, int first, int second) {
        lock.lock();
        try {
            if (owner.get(first) == FREE && owner.get(second) == FREE) {
                pause();
                owner.set(first, philosopher);
                owner.set(second, philosopher);
                return true;
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

    public void releaseBoth(int philosopher, int first, int second) {
        release(first, philosopher);
        release(second, philosopher);
    }

    public int[] owners() {
        int[] copy = new int[owner.length()];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = owner.get(i);
        }
        return copy;
    }

    public int violations() {
        return violations.get();
    }

    public void reset() {
        for (int i = 0; i < owner.length(); i++) {
            owner.set(i, FREE);
        }
        violations.set(0);
    }

    private void pause() {
        if (raceDelayMs > 0) {
            try {
                Thread.sleep(raceDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
