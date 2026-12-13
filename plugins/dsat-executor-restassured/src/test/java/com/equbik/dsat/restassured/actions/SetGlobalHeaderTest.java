package com.equbik.dsat.restassured.actions;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.Status;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SetGlobalHeaderTest {

    private HttpServer server;
    // The request headers of each call, as "name: value" lines of the headers the test sets
    private final List<List<String>> received = new ArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            List<String> seen = new ArrayList<>();
            exchange.getRequestHeaders().forEach((name, values) -> {
                if (name.toLowerCase().startsWith("x-")) {
                    values.forEach(value -> seen.add(name.toLowerCase() + ": " + value));
                }
            });
            seen.sort(String::compareTo);
            received.add(seen);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
        io.restassured.RestAssured.reset();
    }

    private void header(String name, String value) {
        Element element = new Element(1, "scn", "st", "h", name, "x", "", value, null);
        assertEquals(Status.Success, new SetGlobalHeader(null, element).takeAction().getStatus());
    }

    private void get() {
        Element element = new Element(2, "scn", "st", "g", "http://127.0.0.1:" + server.getAddress().getPort() + "/",
                "x", "", "", null);
        assertEquals(Status.Success, new GETRequest(null, element).takeAction().getStatus());
    }

    @Test
    void severalHeadersAreActiveAtOnce() {
        header("X-One", "1");
        header("X-Two", "2");
        get();

        assertEquals(List.of(List.of("x-one: 1", "x-two: 2")), received);
    }

    @Test
    void settingAHeaderAgainReplacesItsValue() {
        header("X-One", "1");
        header("X-Two", "2");
        header("x-one", "new");
        get();

        assertEquals(List.of(List.of("x-one: new", "x-two: 2")), received);
    }

}
