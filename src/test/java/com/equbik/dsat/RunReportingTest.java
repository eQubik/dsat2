package com.equbik.dsat;

import com.equbik.dsat.api.ActionResult;
import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.ExecutorConfig;
import com.equbik.dsat.api.ExecutorPlugin;
import com.equbik.dsat.api.ExecutorRef;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.PluginRegistry;
import com.equbik.dsat.api.ReportConfig;
import com.equbik.dsat.api.ReporterPlugin;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.StepDefinition;
import com.equbik.dsat.api.SuiteInfo;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.output_models.ScenarioResult;
import com.equbik.framework.models.output_models.SuiteResult;
import com.equbik.framework.perform.StubExecution;
import com.equbik.framework.services.dictionaries.Status;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The run is reported to listeners: the reports of the environment and the ones added with .listener(...).
 * The report is written even when a scenario throws, and the exit code says the run failed.
 **/
class RunReportingTest {

    @TempDir
    Path dir;

    private static class Recorder implements RunListener {
        final List<String> events = new ArrayList<>();
        final List<Element> elements = new ArrayList<>();
        SuiteResult suite;

        @Override
        public void suiteStarted(SuiteInfo info) {
            events.add("suiteStarted " + info.scenarios());
        }

        @Override
        public void scenarioFinished(ScenarioResult result) {
            events.add("scenarioFinished " + result.getScenarioName() + " " + result.getStatus());
        }

        @Override
        public void actionFinished(ActionResult result, Element element) {
            events.add("actionFinished " + element.getName() + " " + result.status());
            elements.add(element);
        }

        @Override
        public void suiteFinished(SuiteResult result) {
            events.add("suiteFinished " + result.getStatus());
            suite = result;
        }
    }

    private static class StubPlugin implements DsatPlugin {
        final boolean failToOpen;
        final List<ReporterPlugin> reporters = new ArrayList<>();

        StubPlugin(boolean failToOpen) {
            this.failToOpen = failToOpen;
        }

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
                    if (failToOpen && config.name().equals("broken")) {
                        throw new IllegalStateException("no browser");
                    }
                    return new StubExecution("stub");
                }
            });
            reporters.forEach(registry::reporter);
        }
    }

    private Path env(String reports) throws IOException {
        Path file = dir.resolve("env.json");
        Files.writeString(file, "{\"executor\": {\"s\": {\"type\": \"stub\"}, \"broken\": {\"type\": \"stub\"}}"
                + (reports == null ? "" : ", \"reports\": " + reports) + "}");
        return file;
    }

    private static ScenarioDefinition scenario(String name, String executor, String... actions) {
        List<InlineElement> elements = new ArrayList<>();
        for (int i = 0; i < actions.length; i++) {
            Element element = new Element();
            element.setName("e" + i);
            element.setMarker("m");
            element.setValue("$V");
            element.setActionType(actions[i]);
            elements.add(new InlineElement(element));
        }
        return new ScenarioDefinition(name, null, new ExecutorRef(executor), null,
                List.of(new StepDefinition("st", new ArrayList<>(elements), java.util.Map.of("$V", "substituted"))),
                null, null, null, null);
    }

    private Dsat.Builder builder(StubPlugin plugin, String reports) throws IOException {
        return Dsat.builder().discovery(false).plugin(plugin)
                .action("stub", "Ok", ctx -> ActionResult.success())
                .action("stub", "Fail", ctx -> ActionResult.failed("it failed"))
                .action("stub", "Throw", ctx -> {
                    throw new IllegalArgumentException("it threw");
                })
                .env(env(reports));
    }

    private JsonNode report(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            List<Path> found = files.toList();
            assertEquals(1, found.size(), found.toString());
            return new ObjectMapper().readTree(found.get(0).toFile());
        }
    }

    @Test
    void listenersHearTheRunInOrderAndSkippedActionsToo() throws IOException {
        Recorder recorder = new Recorder();

        RunResult result = builder(new StubPlugin(false), "[]").listener(recorder)
                .scenario(scenario("one", "s", "Ok", "Fail", "Ok"))
                .scenario(scenario("two", "s", "Ok")).build().run();

        assertEquals(List.of(
                "suiteStarted [one, two]",
                "actionFinished e0 Success",
                "actionFinished e1 Failed",
                "actionFinished e2 Skipped",
                "scenarioFinished one Failed",
                "actionFinished e0 Success",
                "scenarioFinished two Success",
                "suiteFinished Failed"), recorder.events);
        assertSame(result.suite(), recorder.suite);
    }

    @Test
    void theListenerGetsTheTemplateElementNotTheSubstitutedOne() throws IOException {
        Recorder recorder = new Recorder();

        builder(new StubPlugin(false), "[]").listener(recorder).scenario(scenario("one", "s", "Ok")).build().run();

        assertEquals("$V", recorder.elements.get(0).getValue());
    }

    @Test
    void aScenarioThatThrowsIsReportedAsFailedAndTheNextOneStillRuns() throws IOException {
        Recorder recorder = new Recorder();

        RunResult result = builder(new StubPlugin(false), "[]").listener(recorder)
                .scenario(scenario("one", "s", "Ok", "Throw", "Ok"))
                .scenario(scenario("two", "s", "Ok")).build().run();

        assertEquals(Status.Failed, result.status());
        assertEquals(1, result.exitCode());
        assertEquals(List.of("suiteStarted [one, two]",
                "actionFinished e0 Success",
                "actionFinished e1 Failed",
                "scenarioFinished one Failed",
                "actionFinished e0 Success",
                "scenarioFinished two Success",
                "suiteFinished Failed"), recorder.events);
        List<com.equbik.framework.models.output_models.ActionResult> actions =
                result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList();
        assertEquals(2, actions.size());
        assertEquals(Status.Failed, actions.get(1).getStatus());
        assertTrue(actions.get(1).getExecutionContent().get("actionInfo").contains("it threw"));
        assertEquals("com.equbik.framework.perform.exceptions.ElementActionException",
                actions.get(1).getExecutionContent().get("exception"));
    }

    @Test
    void theJsonReportIsWrittenWhenAScenarioThrows() throws IOException {
        Path out = dir.resolve("out");

        RunResult result = builder(new StubPlugin(false), "[{\"type\": \"json\", \"output\": \""
                + out.toString().replace("\\", "\\\\") + "\"}]")
                .scenario(scenario("one", "s", "Throw")).build().run();

        JsonNode report = report(out);
        assertTrue(Files.exists(out.resolve(result.suite().getSuiteName() + ".json")));
        assertEquals("Failed", report.get("status").asText());
        JsonNode scenario = report.get("scenarioResultsList").get(0);
        assertEquals("one", scenario.get("scenarioName").asText());
        assertEquals("Failed", scenario.get("status").asText());
        assertEquals("Failed", scenario.get("stepResultsList").get(0).get("status").asText());
    }

    @Test
    void anExecutorThatDoesNotOpenFailsOnlyItsScenario() throws IOException {
        Recorder recorder = new Recorder();

        RunResult result = builder(new StubPlugin(true), "[]").listener(recorder)
                .scenario(scenario("one", "broken", "Ok"))
                .scenario(scenario("two", "s", "Ok")).build().run();

        ScenarioResult first = result.scenarioResults().get(0);
        assertEquals("one", first.getScenarioName());
        assertEquals("scenario setup", first.getStepResultsList().get(0).getStepName());
        assertEquals(Status.Failed, first.getStatus());
        assertEquals(Status.Success, result.scenarioResults().get(1).getStatus());
        assertEquals(Status.Failed, result.status());
        assertEquals("scenarioFinished one Failed", recorder.events.get(1));
    }

    @Test
    void aListenerThatThrowsDoesNotStopTheRunOrTheOtherListeners() throws IOException {
        Recorder recorder = new Recorder();
        RunListener broken = new RunListener() {
            @Override
            public void actionFinished(ActionResult result, Element element) {
                throw new IllegalStateException("broken listener");
            }

            @Override
            public void suiteFinished(SuiteResult result) {
                throw new IllegalStateException("broken listener");
            }
        };

        RunResult result = builder(new StubPlugin(false), "[]").listener(broken).listener(recorder)
                .scenario(scenario("one", "s", "Ok")).build().run();

        assertEquals(Status.Success, result.status());
        assertEquals("suiteFinished Success", recorder.events.get(recorder.events.size() - 1));
    }

    @Test
    void aReporterPlugInIsEnabledByTheEnvironmentAndSeesItsConfig() throws IOException {
        List<String> tags = new ArrayList<>();
        Recorder recorder = new Recorder();
        StubPlugin plugin = new StubPlugin(false);
        plugin.reporters.add(new ReporterPlugin() {
            @Override
            public String type() {
                return "tms";
            }

            @Override
            public RunListener create(ReportConfig config) {
                tags.add(config.type() + ":" + config.get("tag"));
                return recorder;
            }
        });

        builder(plugin, "[{\"type\": \"tms\", \"tag\": \"nightly\"}]")
                .scenario(scenario("one", "s", "Ok")).build().run();

        assertEquals(List.of("tms:nightly"), tags);
        assertEquals("suiteFinished Success", recorder.events.get(recorder.events.size() - 1));
    }

    @Test
    void anUnknownReportTypeFailsAtBuildBeforeAnythingRuns() throws IOException {
        DsatException e = assertThrows(DsatException.class, () -> builder(new StubPlugin(false), "[{\"type\": \"html\"}]")
                .scenario(scenario("one", "s", "Ok")).build());

        assertTrue(e.getMessage().contains("type 'html' with no plug-in. Known types: [json]"), e.getMessage());
    }

    @Test
    void buildWritesNoReport() throws IOException {
        Path out = dir.resolve("out");

        builder(new StubPlugin(false), "[{\"type\": \"json\", \"output\": \""
                + out.toString().replace("\\", "\\\\") + "\"}]").scenario(scenario("one", "s", "Ok")).build();

        assertFalse(Files.exists(out));
    }

}
