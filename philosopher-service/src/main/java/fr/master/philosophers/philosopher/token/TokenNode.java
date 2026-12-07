package fr.master.philosophers.philosopher.token;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import fr.master.philosophers.philosopher.core.LogicalClock;

/**
 * Protocole d'exclusion mutuelle distribuée par jetons (partie 3.3). Classe Java pure, sans Spring :
 * le réseau est abstrait par {@link Network}, ce qui permet de la tester sans HTTP.
 *
 * <h2>Principe</h2>
 * <ul>
 *   <li>Une fourchette = un jeton unique. Au départ, le philosophe i détient le jeton de la fourchette i.</li>
 *   <li>Un philosophe affamé diffuse REQUEST(id, ts, fourchettes) à tous les autres (ts = horloge de Lamport).</li>
 *   <li>Chacun mémorise les requêtes en attente (table {@code pending}) ; elles sont retirées par RELEASE.</li>
 *   <li><b>Règle de transfert</b> : un détenteur de jeton qui ne mange pas avec lui l'envoie à la requête en
 *       attente la plus prioritaire parmi celles qui le demandent. Priorité = (ts, id) croissant : ordre total.</li>
 *   <li>On mange quand on détient les jetons de toutes ses fourchettes ; à la fin, on diffuse RELEASE.</li>
 * </ul>
 *
 * <h2>Propriétés</h2>
 * <ul>
 *   <li><b>Exclusion mutuelle</b> : un jeton n'existe qu'en un exemplaire (le jeton en transit reste dans la
 *       boîte d'envoi de l'expéditeur jusqu'à l'acquittement ; le récepteur ignore les doublons grâce au
 *       numéro de version).</li>
 *   <li><b>Pas d'interblocage</b> : la requête globalement minimale (ts, id) n'est jamais dépossédée de ses
 *       jetons, car personne n'est prioritaire sur elle ; tous les détenteurs finissent par la servir.</li>
 *   <li><b>Pas de famine</b> : l'ordre est FIFO sur l'horloge de Lamport ; au plus N-1 requêtes passent avant
 *       une requête donnée.</li>
 *   <li><b>Pertes de messages</b> : tout message reste dans la boîte d'envoi tant qu'il n'est pas acquitté
 *       (HTTP 200) et est renvoyé périodiquement ; tous les traitements sont idempotents.</li>
 * </ul>
 *
 * Limite : un philosophe qui tombe en panne en détenant des jetons les fait disparaître (pas de régénération).
 */
public class TokenNode {

    public record Request(int requester, long ts, List<Integer> forks) {
    }

    public record Release(int requester, long ts) {
    }

    public record TokenTransfer(int from, int fork, long version) {
    }

    /** Couche réseau : lève une exception si le message n'a pas été acquitté. */
    public interface Network {
        void sendRequest(int to, Request request) throws Exception;

        void sendRelease(int to, Release release) throws Exception;

        void sendToken(int to, TokenTransfer transfer) throws Exception;
    }

    private record Out(int to, Object payload) {
    }

    private final int id;
    private final int peerCount;
    private final List<Integer> myForks;
    private final LogicalClock clock;
    private final Network network;
    private final long retryMs;
    private final Consumer<String> log;

    // --- état protégé par le moniteur de this ---
    private final Map<Integer, Request> pending = new HashMap<>();    // demandeur -> sa requête en attente
    private final Map<Integer, Long> lastReleased = new HashMap<>();  // demandeur -> dernier ts libéré
    private final Set<Integer> held = new TreeSet<>();                // jetons détenus
    private final Map<Integer, Long> version = new HashMap<>();       // fourchette -> dernière version vue
    private final Set<Out> outbox = new LinkedHashSet<>();            // messages non encore acquittés
    private boolean hungry;
    private boolean eating;
    private long myTs;

    private final Object flushLock = new Object();
    private final ScheduledExecutorService sender;

    public TokenNode(int id, int peerCount, List<Integer> myForks, LogicalClock clock,
                     Network network, long retryMs, Consumer<String> log) {
        this.id = id;
        this.peerCount = peerCount;
        this.myForks = List.copyOf(myForks);
        this.clock = clock;
        this.network = network;
        this.retryMs = retryMs;
        this.log = log;
        this.held.add(id); // jeton initial : celui de ma propre fourchette
        this.sender = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "token-sender-" + id);
            t.setDaemon(true);
            return t;
        });
    }

    /** Démarre la retransmission périodique. */
    public void start() {
        sender.scheduleWithFixedDelay(this::flush, retryMs, retryMs, TimeUnit.MILLISECONDS);
    }

    public void stop() {
        sender.shutdownNow();
    }

    // ------------------------------------------------------------------ API du philosophe

    /** Diffuse la demande puis bloque jusqu'à détenir les jetons de toutes mes fourchettes. */
    public void acquire() throws InterruptedException {
        synchronized (this) {
            myTs = clock.tick();
            Request request = new Request(id, myTs, myForks);
            pending.put(id, request);
            hungry = true;
            for (int peer = 0; peer < peerCount; peer++) {
                if (peer != id) {
                    outbox.add(new Out(peer, request));
                }
            }
            log.accept("P" + id + " a faim : diffuse REQUEST(ts=" + myTs + ", forks=" + myForks + ")");
            evaluate();
        }
        scheduleFlush();
        synchronized (this) {
            while (!eating) {
                wait();
            }
        }
    }

    /** Fin du repas : diffuse RELEASE puis redistribue les jetons aux demandeurs en attente. */
    public void release() {
        synchronized (this) {
            eating = false;
            hungry = false;
            pending.remove(id);
            lastReleased.merge(id, myTs, Math::max);
            Release release = new Release(id, myTs);
            for (int peer = 0; peer < peerCount; peer++) {
                if (peer != id) {
                    outbox.add(new Out(peer, release));
                }
            }
            log.accept("P" + id + " a fini de manger : diffuse RELEASE(ts=" + myTs + ")");
            evaluate();
        }
        scheduleFlush();
    }

    // ------------------------------------------------------------------ réception des messages

    public void onRequest(Request request) {
        synchronized (this) {
            clock.update(request.ts());
            if (request.ts() <= lastReleased.getOrDefault(request.requester(), 0L)) {
                return; // requête périmée (RELEASE déjà reçu) : évite les requêtes fantômes
            }
            Request known = pending.get(request.requester());
            if (known != null && known.ts() >= request.ts()) {
                return; // doublon dû à une retransmission
            }
            pending.put(request.requester(), request);
            log.accept("P" + id + " mémorise REQUEST de P" + request.requester()
                    + " (ts=" + request.ts() + ", forks=" + request.forks() + ")");
            evaluate();
        }
        scheduleFlush();
    }

    public void onRelease(Release release) {
        synchronized (this) {
            lastReleased.merge(release.requester(), release.ts(), Math::max);
            Request known = pending.get(release.requester());
            if (known != null && known.ts() <= release.ts()) {
                pending.remove(release.requester());
            }
            evaluate();
        }
        scheduleFlush();
    }

    public void onToken(TokenTransfer transfer) {
        synchronized (this) {
            if (transfer.version() <= version.getOrDefault(transfer.fork(), 0L)) {
                return; // doublon (acquittement perdu côté expéditeur) : on l'ignore
            }
            version.put(transfer.fork(), transfer.version());
            held.add(transfer.fork());
            log.accept("P" + id + " reçoit le jeton F" + transfer.fork()
                    + " (v" + transfer.version() + ") de P" + transfer.from());
            evaluate();
        }
        scheduleFlush();
    }

    // ------------------------------------------------------------------ cœur du protocole

    /** A appeler avec le moniteur de this. Applique la règle de transfert puis teste « puis-je manger ? ». */
    private void evaluate() {
        for (Iterator<Integer> it = held.iterator(); it.hasNext(); ) {
            int fork = it.next();
            if (eating && myForks.contains(fork)) {
                continue; // je mange avec : je ne la rends qu'à la fin du repas
            }
            Request best = mostUrgentRequestFor(fork);
            if (best != null && best.requester() != id) {
                it.remove();
                long v = version.getOrDefault(fork, 0L) + 1;
                version.put(fork, v);
                outbox.add(new Out(best.requester(), new TokenTransfer(id, fork, v)));
                log.accept("P" + id + " envoie le jeton F" + fork + " (v" + v + ") à P" + best.requester()
                        + " [requête ts=" + best.ts() + "]");
            }
        }
        if (hungry && !eating && held.containsAll(myForks)) {
            eating = true;
            hungry = false;
            log.accept("P" + id + " possède les jetons " + myForks + " : il mange");
            notifyAll();
        }
    }

    private Request mostUrgentRequestFor(int fork) {
        Request best = null;
        for (Request r : pending.values()) {
            if (r.forks().contains(fork) && (best == null || hasPriority(r, best))) {
                best = r;
            }
        }
        return best;
    }

    /** Ordre total : timestamp de Lamport, départagé par l'identifiant. */
    private static boolean hasPriority(Request a, Request b) {
        return a.ts() < b.ts() || (a.ts() == b.ts() && a.requester() < b.requester());
    }

    // ------------------------------------------------------------------ envoi et retransmission

    private void scheduleFlush() {
        try {
            sender.execute(this::flush);
        } catch (RejectedExecutionException ignored) {
            // nœud arrêté
        }
    }

    /** Envoie les messages de la boîte d'envoi ; ceux qui échouent restent pour la prochaine tentative. */
    public void flush() {
        synchronized (flushLock) {
            List<Out> snapshot;
            synchronized (this) {
                snapshot = new ArrayList<>(outbox);
            }
            for (Out out : snapshot) {
                try {
                    Object payload = out.payload();
                    if (payload instanceof Request request) {
                        network.sendRequest(out.to(), request);
                    } else if (payload instanceof Release release) {
                        network.sendRelease(out.to(), release);
                    } else if (payload instanceof TokenTransfer transfer) {
                        network.sendToken(out.to(), transfer);
                    }
                    synchronized (this) {
                        outbox.remove(out);
                    }
                } catch (Exception e) {
                    log.accept("P" + id + " : échec d'envoi vers P" + out.to() + " (" + e.getMessage()
                            + "), nouvel essai dans " + retryMs + " ms");
                }
            }
        }
    }

    // ------------------------------------------------------------------ observation

    public synchronized boolean isEating() {
        return eating;
    }

    public synchronized Set<Integer> heldTokens() {
        return new TreeSet<>(held);
    }

    public synchronized Map<String, Object> snapshot() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("id", id);
        state.put("held", new ArrayList<>(held));
        state.put("pending", pending.values().stream()
                .sorted(Comparator.comparingLong(Request::ts).thenComparingInt(Request::requester))
                .map(r -> "P" + r.requester() + "@" + r.ts() + r.forks()).toList());
        state.put("outbox", outbox.size());
        state.put("hungry", hungry);
        state.put("eating", eating);
        state.put("clock", clock.get());
        return state;
    }
}
