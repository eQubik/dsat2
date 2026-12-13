package com.equbik.dsat.restassured.actions;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.testing.MapScenarioContext;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpStatusCheckTest {

    private HttpServer server;
    private final ScenarioContext scenario = new MapScenarioContext();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        reply("/ok", 200, "{\"id\":7}");
        reply("/no-id", 201, "{\"name\":\"x\"}");
        reply("/text", 200, "created");
        reply("/missing", 404, "{\"error\":\"nope\"}");
        reply("/boom", 500, "oops");
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
        io.restassured.RestAssured.reset();
    }

    private void reply(String path, int status, String body) {
        server.createContext(path, exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", body.startsWith("{") ? "application/json" : "text/plain");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private Element element(String path, String expectedStatus) {
        Element element = new Element(5, "scn", "st", "e", "http://127.0.0.1:" + server.getAddress().getPort() + path,
                "x", "{}", "", null);
        if (expectedStatus != null) {
            element.getAttributes().put("expected_status", expectedStatus);
        }
        return element;
    }

    private ActionResult get(String path, String expectedStatus) {
        return new GETRequest(null, element(path, expectedStatus)).takeAction();
    }

    private ActionResult post(String path, String expectedStatus) {
        return new POSTRequest(null, element(path, expectedStatus), scenario).takeAction();
    }

    @Test
    void aSuccessfulResponseIsSuccess() {
        assertEquals(Status.Success, get("/ok", null).getStatus());
    }

    @Test
    void aClientOrServerErrorIsFailedAndShowsTheStatusAndTheBody() {
        for (String path : new String[]{"/missing", "/boom"}) {
            ActionResult result = get(path, null);

            assertEquals(Status.Failed, result.getStatus(), path);
            String text = result.getExecutionContent().toString();
            assertTrue(text.contains("HTTP status") && text.contains("below 400"), text);
        }
    }

    @Test
    void anExpectedErrorStatusIsSuccess() {
        assertEquals(Status.Success, get("/missing", "404").getStatus());
        assertEquals(Status.Success, get("/boom", "4xx, 5xx").getStatus());
        assertEquals(Status.Success, get("/missing", "200,404").getStatus());
    }

    @Test
    void aStatusOutsideTheExpectedOnesIsFailedEvenWhenItIsOk() {
        assertEquals(Status.Failed, get("/ok", "404").getStatus());
        assertEquals(Status.Failed, get("/boom", "404").getStatus());
        assertEquals(Status.Failed, get("/missing", "5xx").getStatus());
    }

    @Test
    void aWrongExpectedStatusIsFailedWithoutSendingTheRequest() {
        ActionResult result = get("/ok", "ok");

        assertEquals(Status.Failed, result.getStatus());
        assertTrue(result.getExecutionContent().toString().contains("expected_status"),
                result.getExecutionContent().toString());
    }

    @Test
    void aPostStoresTheIntegerIdOfTheResponse() {
        assertEquals(Status.Success, post("/ok", null).getStatus());
        assertEquals(7, scenario.get("element.5.id", Integer.class).orElseThrow());
    }

    @Test
    void aPostWithoutAnIdIsStillSuccessAndStoresNothing() {
        assertEquals(Status.Success, post("/no-id", null).getStatus());
        assertEquals(Status.Success, post("/text", null).getStatus());
        assertTrue(scenario.get("element.5.id", Integer.class).isEmpty());
    }

    @Test
    void aFailedPostStoresNothing() {
        assertEquals(Status.Failed, post("/missing", null).getStatus());
        assertTrue(scenario.get("element.5.id", Integer.class).isEmpty());
    }

    @Test
    void theExpectedStatusIsParsedStrictly() {
        assertThrows(IllegalArgumentException.class, () -> ExpectedStatus.of("6xx"));
        assertThrows(IllegalArgumentException.class, () -> ExpectedStatus.of("404,"));
        assertTrue(ExpectedStatus.of(" 2XX ,404").accepts(204));
    }

}
