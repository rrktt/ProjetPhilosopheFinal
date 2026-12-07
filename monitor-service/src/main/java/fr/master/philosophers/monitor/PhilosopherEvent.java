package fr.master.philosophers.monitor;

import java.util.List;

/**
 * Evénement émis par un philosophe : HUNGRY, EATING ou DONE.
 *
 * @param clock     horloge logique LOCALE au philosophe (permet de reconstruire son historique)
 * @param timestamp heure physique d'émission (informative uniquement)
 * @param forks     fourchettes concernées (vide si le philosophe n'en partage aucune)
 */
public record PhilosopherEvent(int philosopher, String type, long clock, long timestamp, List<Integer> forks) {
}
