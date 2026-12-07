package fr.master.philosophers.philosopher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;

import fr.master.philosophers.philosopher.core.LogicalClock;
import fr.master.philosophers.philosopher.token.TokenNode;
import org.junit.jupiter.api.Test;

/**
 * Test de concurrence : N noeuds dans la même JVM, réseau simulé en mémoire (livraison directe).
 *
 * Ce que ce test établit : sur cette exécution, jamais deux philosophes sur la même fourchette et tous les
 * repas servis (ni interblocage ni famine observés). Il ne PROUVE pas la propriété pour toutes les
 * exécutions possibles : cela demanderait une vérification formelle (model checking, TLA+).
 */
class TokenProtocolConcurrencyTest {

    @Test
    void noForkIsEverUsedByTwoPhilosophersAndEveryoneEats() {
        int n = 5;
        int meals = 8;
        Random random = new Random(42);
        TokenNode[] nodes = new TokenNode[n];

        TokenNode.Network network = new TokenNode.Network() {
            @Override
            public void sendRequest(int to, TokenNode.Request r) {
                nodes[to].onRequest(r);
            }

            @Override
            public void sendRelease(int to, TokenNode.Release r) {
                nodes[to].onRelease(r);
            }

            @Override
            public void sendToken(int to, TokenNode.TokenTransfer t) {
                nodes[to].onToken(t);
            }
        };
        for (int i = 0; i < n; i++) {
            nodes[i] = new TokenNode(i, n, List.of(i, (i + 1) % n), new LogicalClock(), network, 20, s -> { });
            nodes[i].start();
        }

        AtomicIntegerArray usersOfFork = new AtomicIntegerArray(n);
        AtomicInteger violations = new AtomicInteger();
        AtomicInteger servedMeals = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
                List<Future<?>> futures = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    final int p = i;
                    futures.add(pool.submit(() -> {
                        int left = p;
                        int right = (p + 1) % n;
                        try {
                            for (int m = 0; m < meals; m++) {
                                Thread.sleep(random.nextInt(5));
                                nodes[p].acquire();
                                if (usersOfFork.incrementAndGet(left) > 1 || usersOfFork.incrementAndGet(right) > 1) {
                                    violations.incrementAndGet();
                                }
                                Thread.sleep(random.nextInt(5));
                                usersOfFork.decrementAndGet(left);
                                usersOfFork.decrementAndGet(right);
                                nodes[p].release();
                                servedMeals.incrementAndGet();
                            }
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        return null;
                    }));
                }
                for (Future<?> f : futures) {
                    f.get();
                }
            });
        } finally {
            pool.shutdownNow();
            for (TokenNode node : nodes) {
                node.stop();
            }
        }
        assertEquals(0, violations.get(), "une fourchette a été utilisée par deux philosophes");
        assertEquals(n * meals, servedMeals.get(), "tous les repas doivent avoir été servis");
    }
}
