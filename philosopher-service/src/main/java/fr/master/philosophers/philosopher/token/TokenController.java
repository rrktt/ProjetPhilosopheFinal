package fr.master.philosophers.philosopher.token;

import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Points d'entrée du protocole : les pairs nous envoient leurs messages ici. Réponse 200 = acquittement. */
@RestController
@RequestMapping("/token")
@ConditionalOnProperty(name = "philosopher.mode", havingValue = "token")
public class TokenController {

    private final TokenNode node;

    public TokenController(TokenNode node) {
        this.node = node;
    }

    @PostMapping("/request")
    public void request(@RequestBody TokenNode.Request request) {
        node.onRequest(request);
    }

    @PostMapping("/release")
    public void release(@RequestBody TokenNode.Release release) {
        node.onRelease(release);
    }

    @PostMapping("/transfer")
    public void transfer(@RequestBody TokenNode.TokenTransfer transfer) {
        node.onToken(transfer);
    }

    @GetMapping("/state")
    public Map<String, Object> state() {
        return node.snapshot();
    }
}
