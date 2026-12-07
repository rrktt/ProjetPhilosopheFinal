package fr.master.philosophers.philosopher.token;

import java.util.List;

import fr.master.philosophers.philosopher.core.Http;
import org.springframework.web.client.RestClient;

/** Messages du protocole échangés en HTTP/JSON. Une réponse 2xx vaut acquittement. */
public class HttpTokenNetwork implements TokenNode.Network {

    private final List<String> peers;
    private final RestClient http = Http.client(300, 1000);

    public HttpTokenNetwork(List<String> peers) {
        this.peers = peers;
    }

    @Override
    public void sendRequest(int to, TokenNode.Request request) {
        post(to, "/token/request", request);
    }

    @Override
    public void sendRelease(int to, TokenNode.Release release) {
        post(to, "/token/release", release);
    }

    @Override
    public void sendToken(int to, TokenNode.TokenTransfer transfer) {
        post(to, "/token/transfer", transfer);
    }

    private void post(int to, String path, Object body) {
        http.post().uri(peers.get(to) + path).body(body).retrieve().toBodilessEntity();
    }
}
