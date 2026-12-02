package com.equbik.framework.perform;

import com.equbik.ExampleFiles;
import com.equbik.framework.adapters.csv.AdapterCSV;
import com.equbik.framework.adapters.csv.MapCSVElements;
import com.equbik.framework.executors.ExecutorRegistry;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.models.input_models.Step;
import com.equbik.framework.models.output_models.ActionResult;
import com.equbik.framework.services.JSONParser;
import com.equbik.framework.services.StaticVariables;
import com.equbik.framework.services.dictionaries.Status;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Characterisation of the whole element -> action path for the RestAssured executor, run against a local JDK HttpServer.
 * The action is found by name in the registry and the related element id is appended by ElementActionPerform.
 **/
class RestScenarioCharacterisationTest {

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        StaticVariables.ids.clear();
        StaticVariables.isConfigured.clear();
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath() + (body.isEmpty() ? "" : " " + body));
            byte[] response = "{\"id\":42}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        io.restassured.RestAssured.reset();
        StaticVariables.ids.clear();
        StaticVariables.isConfigured.clear();
    }

    @Test
    void exampleApiScenarioRunsAgainstALocalServer() {
        Environment environment = JSONParser.parseEnvironment(ExampleFiles.read("env.json"));
        ((ObjectNode) environment.getExecutor().get("restassured").getRaw())
                .put("base_url", "http://127.0.0.1:" + server.getAddress().getPort());
        Scenario scenario = JSONParser.parseScenario(ExampleFiles.read("scenario_api.json"));
        Step step = scenario.getSteps().get(0);
        List<Element> elements = new AdapterCSV(scenario, new MapCSVElements(ExampleFiles.path("elements.csv").toString()))
                .getStepElements().get(step.getStepName());

        StepActionPerform perform = new StepActionPerform(
                ExecutorRegistry.builtIn().open(environment, "restassured", null),
                elements, step.getVariables(), step.getStepName());
        perform.process(Status.Success);

        List<ActionResult> results = perform.getStepResult().getActionResultsList();
        assertEquals(6, results.size());
        assertTrue(results.stream().allMatch(r -> r.getStatus() == Status.Success), results.toString());
        // POST/PUT bodies get their variables substituted by action name (B1 fixed)
        assertEquals(List.of(
                "GET /api/v1/users",
                "POST /api/v1/users {\"username\": \"emil\"}",
                "GET /api/v1/users/42",
                "PUT /api/v1/users/42 {\"username\": \"emil2\"}",
                "DELETE /api/v1/users/42",
                "GET /api/v1/users"), requests);
        assertEquals(Map.of("11", 42), StaticVariables.ids);
    }

}
