package fr.master.philosophers.philosopher.core;

import java.util.List;

/** Comment un philosophe obtient ses deux fourchettes. Une implémentation par mode. */
public interface ForkStrategy {

    /** Bloque jusqu'à ce que le philosophe détienne ses deux fourchettes. */
    void acquire() throws InterruptedException;

    void release();

    /** Fourchettes partagées utilisées (vide si aucune ressource n'est partagée). */
    List<Integer> forks();
}
