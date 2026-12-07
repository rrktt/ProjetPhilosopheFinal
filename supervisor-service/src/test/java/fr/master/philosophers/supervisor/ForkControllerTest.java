package fr.master.philosophers.supervisor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;

/** Test d'intégration : vrai serveur HTTP sur un port aléatoire. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"supervisor.race-delay-ms=0", "supervisor.forks=5"})
class ForkControllerTest {

    @Autowired
    TestRestTemplate rest;

    @BeforeEach
    void reset() {
        rest.postForObject("/forks/reset", null, Void.class);
    }

    @Test
    void naiveProtocolOverHttp() {
        assertEquals(Boolean.TRUE, rest.getForObject("/forks/0/available", Boolean.class));
        assertEquals(Boolean.TRUE, rest.postForObject("/forks/0/take?philosopher=1", null, Boolean.class));
        assertEquals(Boolean.FALSE, rest.getForObject("/forks/0/available", Boolean.class));
        assertEquals(Boolean.FALSE, rest.postForObject("/forks/0/take?philosopher=2", null, Boolean.class));
        rest.postForObject("/forks/0/release?philosopher=1", null, Void.class);
        assertEquals(Boolean.TRUE, rest.getForObject("/forks/0/available", Boolean.class));
    }

    @Test
    void acquireAndReleaseBothOverHttp() {
        assertTrue(rest.postForObject("/forks/acquire?philosopher=0&first=0&second=1", null, Boolean.class));
        assertFalse(rest.postForObject("/forks/acquire?philosopher=1&first=1&second=2", null, Boolean.class));
        rest.postForObject("/forks/release-both?philosopher=0&first=0&second=1", null, Void.class);
        assertTrue(rest.postForObject("/forks/acquire?philosopher=1&first=1&second=2", null, Boolean.class));
    }
}
