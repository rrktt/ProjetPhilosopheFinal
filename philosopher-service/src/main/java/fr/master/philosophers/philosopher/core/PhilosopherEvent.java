package fr.master.philosophers.philosopher.core;

import java.util.List;

public record PhilosopherEvent(int philosopher, String type, long clock, long timestamp, List<Integer> forks) {
}
