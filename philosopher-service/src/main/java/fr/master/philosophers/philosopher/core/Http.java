package fr.master.philosophers.philosopher.core;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

public final class Http {

    private Http() {
    }

    /** Client REST avec délais d'attente (timeouts) : un pair injoignable ne bloque jamais indéfiniment. */
    public static RestClient client(int connectTimeoutMs, int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return RestClient.builder().requestFactory(factory).build();
    }
}
