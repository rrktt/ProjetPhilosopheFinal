package fr.master.philosophers.philosopher.core;

import java.util.List;

public interface EventPublisher {
    void publish(String type, List<Integer> forks);
}
