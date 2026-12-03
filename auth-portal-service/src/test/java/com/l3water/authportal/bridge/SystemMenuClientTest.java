package com.l3water.authportal.bridge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SystemMenuClientTest {

    @Test
    void strictLookupDistinguishesEmptyAuthorizationFromServiceFailure() throws Exception {
        AtomicInteger status = new AtomicInteger(200);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/vdms/system/menu/my", exchange -> {
            byte[] body = (status.get() == 200 ? "[]" : "unavailable")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            SystemMenuClient client = new SystemMenuClient(
                    "http://127.0.0.1:" + server.getAddress().getPort());
            assertThat(client.collectMenuNamesStrict("Bearer test")).isEmpty();

            status.set(503);
            assertThatThrownBy(() -> client.collectMenuNamesStrict("Bearer test"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("503");
        } finally {
            server.stop(0);
        }
    }
}
