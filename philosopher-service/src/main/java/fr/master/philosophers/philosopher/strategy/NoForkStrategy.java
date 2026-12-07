package fr.master.philosophers.philosopher.strategy;

import java.util.List;

import fr.master.philosophers.philosopher.core.ForkStrategy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Partie 1 – « philosophes gâtés » : aucune ressource partagée, tout le monde mange quand il veut. */
@Component
@ConditionalOnProperty(name = "philosopher.mode", havingValue = "spoiled", matchIfMissing = true)
public class NoForkStrategy implements ForkStrategy {

    @Override
    public void acquire() {
        // rien à acquérir
    }

    @Override
    public void release() {
        // rien à rendre
    }

    @Override
    public List<Integer> forks() {
        return List.of();
    }
}
