package fr.master.philosophers.philosopher.core;

/** Horloge logique de Lamport, locale au philosophe. */
public class LogicalClock {

    private long time;

    /** Evénement local : l'horloge avance. */
    public synchronized long tick() {
        return ++time;
    }

    /** Réception d'un message estampillé : max(locale, reçue) + 1. */
    public synchronized long update(long received) {
        time = Math.max(time, received) + 1;
        return time;
    }

    public synchronized long get() {
        return time;
    }
}
