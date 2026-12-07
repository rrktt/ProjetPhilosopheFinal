package fr.master.philosophers.philosopher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.util.List;

import fr.master.philosophers.philosopher.core.LogicalClock;
import fr.master.philosophers.philosopher.token.TokenNode;
import fr.master.philosophers.philosopher.token.TokenNode.Release;
import fr.master.philosophers.philosopher.token.TokenNode.Request;
import fr.master.philosophers.philosopher.token.TokenNode.TokenTransfer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests unitaires du protocole : le réseau est remplacé par un mock Mockito. */
class TokenNodeTest {

    private TokenNode.Network network;
    private LogicalClock clock;
    private TokenNode node;

    @BeforeEach
    void setUp() {
        network = mock(TokenNode.Network.class);
        clock = new LogicalClock();
    }

    @AfterEach
    void tearDown() {
        if (node != null) {
            node.stop();
        }
    }

    private TokenNode node(int id, int n, long retryMs) {
        node = new TokenNode(id, n, List.of(id, (id + 1) % n), clock, network, retryMs, s -> { });
        return node;
    }

    private Thread acquireInBackground(TokenNode n) {
        Thread t = new Thread(() -> {
            try {
                n.acquire();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        });
        t.start();
        return t;
    }

    @Test
    void hungryPhilosopherBroadcastsRequestAndEatsOnceItHoldsBothTokens() throws Exception {
        TokenNode p0 = node(0, 3, 100_000);
        Thread t = acquireInBackground(p0);

        verify(network, timeout(2000)).sendRequest(eq(1), any(Request.class));
        verify(network, timeout(2000)).sendRequest(eq(2), any(Request.class));
        assertFalse(p0.isEating(), "il lui manque encore le jeton de F1");

        p0.onToken(new TokenTransfer(1, 1, 1));
        t.join(2000);
        assertTrue(p0.isEating());
        assertEquals(List.of(0, 1), List.copyOf(p0.heldTokens()));
    }

    @Test
    void lowerTimestampHasPriorityEvenOverMyOwnRequest() throws Exception {
        clock.update(10);                       // mon horloge vaut 11, ma requête aura ts = 12
        TokenNode p1 = node(1, 3, 100_000);     // P1 détient F1 et a besoin de F1, F2
        acquireInBackground(p1);
        verify(network, timeout(2000)).sendRequest(eq(0), any(Request.class));

        p1.onRequest(new Request(0, 15, List.of(0, 1)));   // moins prioritaire que moi : je garde F1
        verify(network, after(300).never()).sendToken(anyInt(), any(TokenTransfer.class));

        p1.onRequest(new Request(2, 3, List.of(1, 2)));    // plus prioritaire : F1 part chez P2
        verify(network, timeout(2000)).sendToken(2, new TokenTransfer(1, 1, 1));
    }

    @Test
    void equalTimestampsAreBrokenByLowestId() throws Exception {
        clock.update(10);
        TokenNode p1 = node(1, 3, 100_000);
        acquireInBackground(p1);                            // ma requête : ts = 12
        verify(network, timeout(2000)).sendRequest(eq(0), any(Request.class));

        p1.onRequest(new Request(0, 12, List.of(0, 1)));    // même ts, id plus petit : P0 passe avant
        verify(network, timeout(2000)).sendToken(0, new TokenTransfer(1, 1, 1));
    }

    @Test
    void duplicateOrLateTokenIsIgnored() throws Exception {
        TokenNode p0 = node(0, 3, 100_000);
        Thread t = acquireInBackground(p0);
        verify(network, timeout(2000)).sendRequest(eq(1), any(Request.class));
        p0.onToken(new TokenTransfer(1, 1, 1));
        t.join(2000);
        p0.release();

        p0.onRequest(new Request(2, 50, List.of(1, 2)));    // P2 réclame F1 : le jeton repart en version 2
        verify(network, timeout(2000)).sendToken(2, new TokenTransfer(0, 1, 2));

        p0.onToken(new TokenTransfer(1, 1, 1));             // retransmission tardive de l'ancien envoi
        assertFalse(p0.heldTokens().contains(1), "le doublon ne doit pas recréer un jeton");
    }

    @Test
    void requestReceivedAfterItsReleaseIsIgnored() throws Exception {
        TokenNode p1 = node(1, 3, 100_000);
        p1.onRelease(new Release(0, 5));
        p1.onRequest(new Request(0, 5, List.of(0, 1)));     // requête fantôme (messages inversés)

        verify(network, after(300).never()).sendToken(anyInt(), any(TokenTransfer.class));
        assertTrue(p1.heldTokens().contains(1));
    }

    @Test
    void tokenIsKeptWhileEating() throws Exception {
        TokenNode p0 = node(0, 3, 100_000);
        Thread t = acquireInBackground(p0);
        verify(network, timeout(2000)).sendRequest(eq(1), any(Request.class));
        p0.onToken(new TokenTransfer(1, 1, 1));
        t.join(2000);
        assertTrue(p0.isEating());

        p0.onRequest(new Request(2, 1, List.of(1, 2)));     // même très prioritaire, on ne coupe pas un repas
        verify(network, after(300).never()).sendToken(anyInt(), any(TokenTransfer.class));

        p0.release();                                       // à la fin du repas, F1 est transmise
        verify(network, timeout(2000)).sendToken(eq(2), any(TokenTransfer.class));
    }

    @Test
    void lamportClockAdvancesOnReceive() {
        TokenNode p1 = node(1, 3, 100_000);
        p1.onRequest(new Request(0, 100, List.of(0, 1)));
        assertTrue(clock.get() > 100);
    }
}
