package fr.master.philosophers.philosopher;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test d'intégration Spring : le philosophe P1 (sur 3) est lancé en mode token. Ses pairs ne tournent pas
 * (ports fermés) : le test vérifie la couche HTTP, la mémorisation des requêtes et le transfert du jeton
 * (le jeton reste dans la boîte d'envoi tant qu'il n'est pas acquitté).
 */
@SpringBootTest(properties = {
        "philosopher.mode=token", "philosopher.id=1", "philosopher.count=3", "philosopher.autostart=false",
        "philosopher.peers=http://localhost:59991,http://localhost:59992,http://localhost:59993"})
@AutoConfigureMockMvc
class TokenControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void requestIsMemorisedAndTokenIsHandedOver() throws Exception {
        mvc.perform(post("/token/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requester\":0,\"ts\":5,\"forks\":[0,1]}"))
                .andExpect(status().isOk());

        mvc.perform(get("/token/state"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.held").isEmpty())          // F1 a été cédée à P0 (requête prioritaire)
                .andExpect(jsonPath("$.outbox").value(1))         // ... en attente d'acquittement (aucun pair ne tourne)
                .andExpect(jsonPath("$.pending[0]").value("P0@5[0, 1]"));
    }

    @Test
    void releaseIsAcceptedEvenForUnknownRequest() throws Exception {
        mvc.perform(post("/token/release").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requester\":2,\"ts\":9}"))
                .andExpect(status().isOk());
    }
}
