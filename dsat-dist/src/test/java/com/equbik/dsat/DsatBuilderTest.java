package com.equbik.dsat;

import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ActionResult;
import com.equbik.dsat.api.DsatAction;
import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.ElementRef;
import com.equbik.dsat.api.ExecutorConfig;
import com.equbik.dsat.api.ExecutorPlugin;
import com.equbik.dsat.api.ExecutorRef;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.PluginRegistry;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.StepDefinition;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.testing.StubExecution;
import com.equbik.dsat.restassured.RestAssuredPlugin;
import com.equbik.dsat.selenium.SeleniumPlugin;
import com.equbik.dsat.api.Status;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The builder is the one entry point: discovery, explicit registration, validation in build(), run().
 * A second scenario format (LineScenarioSourcePlugin) is added with .plugin(...) and no change to core.
 **/
class DsatBuilderTest {

    @TempDir
    Path dir;

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
        io.restassured.RestAssured.reset();
    }

    // A "stub" executor that opens sessions without any driver, plus the format of tests
    private static class TestPlugin implements DsatPlugin {
        final List<String> opened = new ArrayList<>();

        @Override
        public String id() {
            return "test";
        }

        @Override
        public void register(PluginRegistry registry) {
            registry.executor(new ExecutorPlugin() {
                @Override
                public String type() {
                    return "stub";
                }

                @Override
                public ExecutorSession open(ExecutorConfig config, ScenarioContext context) {
                    opened.add(config.name());
                    return new StubExecution("stub");
                }
            });
            registry.scenarioSource(new LineScenarioSourcePlugin());
        }
    }

    @DsatAction(executor = "stub", name = "Annotated")
    public static class AnnotatedAction implements com.equbik.dsat.api.Action {
        @Override
        public ActionResult execute(ActionContext context) {
            return ActionResult.success();
        }
    }

    public static class NotAnnotatedAction implements com.equbik.dsat.api.Action {
        @Override
        public ActionResult execute(ActionContext context) {
            return ActionResult.success();
        }
    }

    private Path write(String name, String content) throws IOException {
        Path file = dir.resolve(name);
        Files.writeString(file, content);
        return file;
    }

    private Path stubEnv() throws IOException {
        return write("env.json", "{\"executor\": {\"s\": {\"type\": \"stub\"}}, \"reports\": []}");
    }

    private static Element element(String name, String action) {
        Element element = new Element();
        element.setName(name);
        element.setMarker("m");
        element.setActionType(action);
        return element;
    }

    private static ScenarioDefinition scenario(String name, String executor, String action) {
        Element element = element("e", action);
        return new ScenarioDefinition(name, null, new ExecutorRef(executor), null,
                List.of(new StepDefinition("st", List.of(new InlineElement(element)), null)), null, null, null, null);
    }

    @Test
    void aSecondScenarioFormatIsAddedWithoutTouchingCore() throws IOException {
        TestPlugin plugin = new TestPlugin();
        Path file = write("suite.lines", "scenario viaLines s\nstep one\nStub x\nStub y\n");

        RunResult result = Dsat.builder().discovery(false).plugin(plugin)
                .action("stub", "Stub", ctx -> ActionResult.success())
                .env(stubEnv()).scenarios(file.toString()).build().run();

        assertEquals(Status.Success, result.status());
        assertEquals(0, result.exitCode());
        assertEquals(1, result.scenarioResults().size());
        assertEquals("viaLines", result.scenarioResults().get(0).getScenarioName());
        assertEquals(2, result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList().size());
        assertEquals(List.of("s"), plugin.opened);
    }

    @Test
    void buildIsADryRunThatOpensNothing() throws IOException {
        TestPlugin plugin = new TestPlugin();

        Dsat.builder().discovery(false).plugin(plugin).action(AnnotatedAction.class)
                .env(stubEnv()).scenario(scenario("a", "s", "Annotated")).build();

        assertTrue(plugin.opened.isEmpty());
    }

    @Test
    void scenariosRunInTheOrderTheyAreGivenAndTheSameOneRunsTwice() throws IOException {
        TestPlugin plugin = new TestPlugin();
        ScenarioDefinition first = scenario("first", "s", "Annotated");

        RunResult result = Dsat.builder().discovery(false).plugin(plugin).actions(AnnotatedAction.class)
                .env(stubEnv()).scenario(first).scenario(scenario("second", "s", "Annotated")).scenario(first)
                .build().run();

        assertEquals(List.of("first", "second", "first"),
                result.scenarioResults().stream().map(r -> r.getScenarioName()).toList());
    }

    @Test
    void aFailedActionFailsTheRunAndSetsTheExitCode() throws IOException {
        RunResult result = Dsat.builder().discovery(false).plugin(new TestPlugin())
                .action("stub", "Boom", ctx -> ActionResult.failed("boom"))
                .env(stubEnv()).scenario(scenario("a", "s", "Boom")).build().run();

        assertEquals(Status.Failed, result.status());
        assertEquals(1, result.exitCode());
    }

    @Test
    void anUnregisteredActionFailsAtBuildWithTheKnownActions() throws IOException {
        ValidationException e = assertThrows(ValidationException.class, () -> Dsat.builder().discovery(false)
                .plugin(new TestPlugin()).env(stubEnv()).scenario(scenario("a", "s", "Annotated")).build());

        assertTrue(e.getMessage().contains("unknown action 'Annotated' for executor 'stub'"), e.getMessage());
    }

    @Test
    void anActionClassWithoutTheAnnotationIsAnError() {
        assertThrows(IllegalArgumentException.class, () -> Dsat.builder().discovery(false)
                .action(NotAnnotatedAction.class).env("env.json").scenario(scenario("a", "s", "x")).build());
    }

    @Test
    void discoveryOffRegistersNothingByItself() throws IOException {
        Path env = write("env.json", "{\"executor\": {\"api\": {\"type\": \"restassured\"}}}");

        ValidationException e = assertThrows(ValidationException.class, () -> Dsat.builder().discovery(false)
                .env(env).scenario(scenario("a", "api", "GETRequest")).build());

        assertTrue(e.getMessage().contains("type 'restassured' with no plug-in"), e.getMessage());
    }

    @Test
    void discoveryFindsThePlugInsOfTheClassPath() throws IOException {
        Path env = write("env.json", "{\"executor\": {\"api\": {\"type\": \"restassured\"}, "
                + "\"ui\": {\"type\": \"selenium\"}}}");

        assertDoesNotThrow(() -> Dsat.builder()
                .env(env).scenario(scenario("a", "api", "GETRequest")).scenario(scenario("b", "ui", "ClickElement"))
                .build());
    }

    @Test
    void aPlugInFoundTwiceCollapsesAndAnotherWithTheSameIdFails() throws IOException {
        Path env = write("env.json", "{\"executor\": {\"api\": {\"type\": \"restassured\"}}}");

        assertDoesNotThrow(() -> Dsat.builder().plugin(new RestAssuredPlugin()).plugin(new RestAssuredPlugin())
                .env(env).scenario(scenario("a", "api", "GETRequest")).build());

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> Dsat.builder().discovery(false)
                .plugin(new RestAssuredPlugin()).plugin(new SeleniumPlugin() {
                    @Override
                    public String id() {
                        return "restassured";
                    }
                }).env(env).scenario(scenario("a", "api", "GETRequest")).build());
        assertTrue(e.getMessage().contains("duplicate plug-in id 'restassured'"), e.getMessage());
        assertTrue(e.getMessage().contains(RestAssuredPlugin.class.getName() + " ("), e.getMessage());
        assertTrue(e.getMessage().contains("DsatBuilderTest$1 ("), e.getMessage());
    }

    @Test
    void aDifferentActionWithTheSameExecutorAndNameFails() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> Dsat.builder().discovery(false)
                .action("stub", "Same", ctx -> ActionResult.success())
                .action("stub", "Same", ctx -> ActionResult.failed("other"))
                .env("env.json").scenario(scenario("a", "s", "Same")).build());

        assertTrue(e.getMessage().contains("duplicate action stub:Same"), e.getMessage());
    }

    @Test
    void theEnvironmentAndTheScenariosAreRequired() throws IOException {
        DsatException noEnv = assertThrows(DsatException.class,
                () -> Dsat.builder().scenario(scenario("a", "s", "x")).build());
        assertTrue(noEnv.getMessage().contains("No environment file"), noEnv.getMessage());

        DsatException missing = assertThrows(DsatException.class,
                () -> Dsat.builder().env(dir.resolve("none.json")).scenario(scenario("a", "s", "x")).build());
        assertTrue(missing.getMessage().contains("Can't read the environment file"), missing.getMessage());

        DsatException broken = assertThrows(DsatException.class,
                () -> Dsat.builder().env(write("bad.json", "{not json")).scenario(scenario("a", "s", "x")).build());
        assertTrue(broken.getMessage().contains("Can't parse the environment file"), broken.getMessage());

        DsatException unknownKey = assertThrows(DsatException.class, () -> Dsat.builder()
                .env(write("unknown.json", "{\"executor\": {}, \"inputs\": {}}")).scenario(scenario("a", "s", "x")).build());
        assertTrue(unknownKey.getMessage().contains("Unrecognized field \"inputs\""), unknownKey.getMessage());
        Path env = stubEnv();
        DsatException noScenarios = assertThrows(DsatException.class, () -> Dsat.builder().env(env).build());
        assertTrue(noScenarios.getMessage().contains("No scenarios given"), noScenarios.getMessage());
    }

    @Test
    void aScenarioFileThatCanNotBeReadFailsAtBuild() throws IOException {
        Path env = stubEnv();

        DsatException e = assertThrows(DsatException.class,
                () -> Dsat.builder().env(env).scenarios(dir.resolve("none.json").toString()).build());

        assertTrue(e.getMessage().contains("none.json"), e.getMessage());
    }

    @Test
    void jsonScenariosRunAgainstALocalServer() throws IOException {
        List<String> requests = new CopyOnWriteArrayList<>();
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            byte[] response = "{\"id\":1}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        Path env = write("env.json", "{\"executor\": {\"api\": {\"type\": \"restassured\", \"base_url\": "
                + "\"http://127.0.0.1:" + server.getAddress().getPort() + "\"}}, \"reports\": []}");
        Path scenario = write("scenario.json", """
                {"name": "ping", "executor": {"name": "api"}, "steps": [{"step_name": "st", "elements": [
                  {"name": "ping", "action": "GETRequest", "marker": "/ping"}, "ping"]}]}""");

        RunResult result = Dsat.builder().env(env).scenarios(scenario.toString()).build().run();

        assertEquals(Status.Success, result.status(), result.suite().toString());
        assertEquals(List.of("GET /ping", "GET /ping"), requests);
        assertNotNull(result.suite().getSuiteName());
    }

    @Test
    void relativeAdapterPathIsTakenRelativeToTheEnvironmentFile() throws IOException {
        write("elements.csv", "id,scenario,step,name,marker,action_type,code,value,related_element\n"
                + "1,mixed,st,stored,m,Stub,,,\n");
        Path env = write("env.json", "{\"executor\": {\"s\": {\"type\": \"stub\"}}, \"adapter\": {\"adapter\": \"csv\", "
                + "\"adapter_path\": \"elements.csv\"}, \"reports\": []}");
        ScenarioDefinition scenario = new ScenarioDefinition("mixed", null, new ExecutorRef(null), null,
                List.of(new StepDefinition("st", List.of(new ElementRef("stored")), Map.of())),
                null, null, null, null);

        RunResult result = Dsat.builder().discovery(false).plugin(new TestPlugin())
                .action("stub", "Stub", ctx -> ActionResult.success()).env(env).scenario(scenario).build().run();

        assertEquals(Status.Success, result.status());
    }

    @Test
    void elementsOfTheStorageAndInlineElementsCanBeMixed() throws IOException {
        Path elements = write("elements.csv", "id,scenario,step,name,marker,action_type,code,value,related_element\n"
                + "1,mixed,st,stored,m,Stub,,,\n");
        Path env = write("env.json", "{\"executor\": {\"s\": {\"type\": \"stub\"}}, \"adapter\": {\"adapter\": \"csv\", "
                + "\"adapter_path\": \"" + elements.toString().replace("\\", "\\\\") + "\"}, \"reports\": []}");
        ScenarioDefinition scenario = new ScenarioDefinition("mixed", null, new ExecutorRef(null), null,
                List.of(new StepDefinition("st", List.of(new ElementRef("stored"),
                        new InlineElement(element("inline", "Stub"))), Map.of())),
                null, null, null, null);

        RunResult result = Dsat.builder().discovery(false).plugin(new TestPlugin())
                .action("stub", "Stub", ctx -> ActionResult.success()).env(env).scenario(scenario).build().run();

        assertEquals(2, result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList().size());
        assertEquals(Status.Success, result.status());
    }

}
