package com.equbik.dsat.core.perform;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.InputRef;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.core.context.DefaultScenarioContext;
import com.equbik.dsat.core.context.DefaultSuiteContext;
import com.equbik.dsat.core.executors.ExecutorRegistry;
import com.equbik.dsat.core.input.json.JsonScenarioSourcePlugin;
import com.equbik.dsat.core.models.input_models.Environment;
import com.equbik.dsat.core.pipeline.ExecutableStep;
import com.equbik.dsat.core.pipeline.ScenarioPlanner;
import com.equbik.dsat.core.services.JSONParser;
import com.equbik.dsat.testing.BuiltIns;
import com.equbik.dsat.testing.ExampleFiles;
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
import java.util.HashMap;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Characterisation of the whole element -> action path for the RestAssured executor, run against a local JDK HttpServer.
 * The action is found by name in the registry, the variables are substituted on element copies
 * and the related element id is appended by RestActions.prepare.
 **/
class RestScenarioCharacterisationTest {

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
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
    }

    @Test
    void exampleApiScenarioRunsAgainstALocalServer() {
        Environment environment = JSONParser.parseEnvironment(ExampleFiles.read("env.json"));
        ((ObjectNode) environment.getExecutor().get("restassured").getRaw())
                .put("base_url", "http://127.0.0.1:" + server.getAddress().getPort());
        ((ObjectNode) environment.getAdapter().getRaw()).put("adapter_path", ExampleFiles.path("elements.csv").toString());
        ScenarioDefinition definition = new JsonScenarioSourcePlugin()
                .load(new InputRef(ExampleFiles.path("scenario_api.json").toString())).get(0);
        ExecutorRegistry executors = BuiltIns.executors();
        ExecutableStep step = new ScenarioPlanner(environment, executors, BuiltIns.elementSources(),
                BuiltIns.actions()).plan(List.of(definition)).get(0).steps().get(0);
        List<Element> elements = step.elements();

        DefaultScenarioContext context = new DefaultScenarioContext(new DefaultSuiteContext());
        StepActionPerform perform = new StepActionPerform(
                executors.open(environment, "restassured", context),
                elements, new HashMap<>(step.variables()), step.name(), context, BuiltIns.actions());
        perform.process(Status.Success);

        List<ActionResult> results = perform.getStepResult().getActionResultsList();
        assertEquals(6, results.size());
        assertTrue(results.stream().allMatch(r -> r.getStatus() == Status.Success), results.toString());
        // POST/PUT bodies get their variables substituted generically (B1 fixed)
        assertEquals(List.of(
                "GET /api/v1/users",
                "POST /api/v1/users {\"username\": \"emil\"}",
                "GET /api/v1/users/42",
                "PUT /api/v1/users/42 {\"username\": \"emil2\"}",
                "DELETE /api/v1/users/42",
                "GET /api/v1/users"), requests);
        assertEquals(Optional.of(42), context.get("element.11.id", Integer.class));
        assertTrue(elements.stream().noneMatch(e -> e.getMarker().matches(".*/42")), "the templates stay untouched");
    }

}
