package fr.master.philosophers.philosopher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;

/** Mode « philosophes gâtés » avec un vrai serveur HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "philosopher.mode=spoiled", "philosopher.id=0", "philosopher.autostart=false"})
class PhilosopherApplicationTest {

    @Autowired
    TestRestTemplate rest;

    @Test
    @SuppressWarnings("unchecked")
    void statusEndpointDescribesThePhilosopher() {
        var status = rest.getForObject("/philosopher", java.util.Map.class);
        assertEquals("spoiled", status.get("mode"));
        assertEquals("NOT_STARTED", status.get("state"));
    }
}
