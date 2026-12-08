package app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MetricsTest {

    private static HttpServer server;
    private static String base;

    @BeforeAll
    static void start() throws IOException {
        server = Main.create(0);
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void metricsCountRequestsByRoute() throws Exception {
        get("/convert?from=USD&to=KZT&amount=10");
        get("/some/random/path");
        HttpResponse<String> r = get("/metrics");
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("# TYPE http_requests_total counter"));
        assertTrue(r.body().contains("# TYPE http_request_duration_seconds histogram"));
        assertTrue(r.body().contains("route=\"/convert\",code=\"200\""));
        assertTrue(r.body().contains("route=\"unmatched\",code=\"404\""));
        assertTrue(r.body().contains("http_request_duration_seconds_bucket{method=\"GET\",route=\"/convert\",le=\"+Inf\"}"));
    }
}
