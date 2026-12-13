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
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.results.ScenarioResult;
import com.equbik.dsat.api.results.StepResult;
import com.equbik.dsat.api.results.SuiteResult;
import com.equbik.dsat.api.testing.StubExecution;
import com.equbik.dsat.api.Status;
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

    // Also hears the scenario and step events, so the order of the whole run can be asserted
    private static class FullRecorder extends Recorder {
        final List<StepResult> steps = new ArrayList<>();

        @Override
        public void scenarioStarted(String scenarioName) {
            events.add("scenarioStarted " + scenarioName);
        }

        @Override
        public void stepStarted(String scenarioName, String stepName) {
            events.add("stepStarted " + scenarioName + "/" + stepName);
        }

        @Override
        public void stepFinished(StepResult result) {
            events.add("stepFinished " + result.getStepName() + " " + result.getStatus());
            steps.add(result);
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
            element.setValue("BadRef".equals(actions[i]) ? "${env:DSAT_TEST_VARIABLE_THAT_IS_NOT_SET}" : "$V");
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
                // Its element has a placeholder that does not substitute: the scenario is aborted before it runs.
                // build() would report it, so that check is off here
                .checkEnvVariables(false)
                .action("stub", "BadRef", ctx -> ActionResult.success())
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
    void theListenerHearsScenarioAndStepEventsAroundTheActions() throws IOException {
        FullRecorder recorder = new FullRecorder();

        builder(new StubPlugin(false), "[]").listener(recorder)
                .scenario(scenario("one", "s", "Ok", "Fail", "Ok"))
                .scenario(scenario("two", "s", "Ok")).build().run();

        assertEquals(List.of(
                "suiteStarted [one, two]",
                "scenarioStarted one",
                "stepStarted one/st",
                "actionFinished e0 Success",
                "actionFinished e1 Failed",
                "actionFinished e2 Skipped",
                "stepFinished st Failed",
                "scenarioFinished one Failed",
                "scenarioStarted two",
                "stepStarted two/st",
                "actionFinished e0 Success",
                "stepFinished st Success",
                "scenarioFinished two Success",
                "suiteFinished Failed"), recorder.events);
    }

    @Test
    void aStepThatThrowsIsFinishedWithItsFailedActionBeforeTheScenarioIsReported() throws IOException {
        FullRecorder recorder = new FullRecorder();

        RunResult result = builder(new StubPlugin(false), "[]").listener(recorder)
                .scenario(scenario("one", "s", "Ok", "BadRef", "Ok")).build().run();

        assertEquals(List.of(
                "suiteStarted [one]",
                "scenarioStarted one",
                "stepStarted one/st",
                "actionFinished e0 Success",
                "actionFinished e1 Failed",
                "actionFinished e2 Skipped",
                "stepFinished st Failed",
                "scenarioFinished one Failed",
                "suiteFinished Failed"), recorder.events);
        List<com.equbik.dsat.api.results.ActionResult> actions = recorder.steps.get(0).getActionResultsList();
        assertEquals(3, actions.size());
        assertEquals(Status.Failed, actions.get(1).getStatus());
        assertEquals(Status.Skipped, actions.get(2).getStatus());
        assertEquals(3, result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList().size());
    }

    @Test
    void anAbortedScenarioReportsTheStepsAfterTheFailingOneAsSkipped() throws IOException {
        FullRecorder recorder = new FullRecorder();
        ScenarioDefinition base = scenario("one", "s", "Ok", "BadRef", "Ok");
        StepDefinition first = base.steps().get(0);
        Element later = new Element();
        later.setName("late");
        later.setMarker("m");
        later.setValue("v");
        later.setActionType("Ok");
        StepDefinition second = new StepDefinition("st2", new ArrayList<>(List.of(new InlineElement(later))),
                java.util.Map.of());
        ScenarioDefinition scenario = new ScenarioDefinition("one", null, new ExecutorRef("s"), null,
                List.of(first, second), null, null, null, null);

        RunResult result = builder(new StubPlugin(false), "[]").listener(recorder).scenario(scenario).build().run();

        assertEquals(List.of(
                "suiteStarted [one]",
                "scenarioStarted one",
                "stepStarted one/st",
                "actionFinished e0 Success",
                "actionFinished e1 Failed",
                "actionFinished e2 Skipped",
                "stepFinished st Failed",
                "stepStarted one/st2",
                "actionFinished late Skipped",
                "stepFinished st2 Skipped",
                "scenarioFinished one Failed",
                "suiteFinished Failed"), recorder.events);
        List<StepResult> steps = result.scenarioResults().get(0).getStepResultsList();
        assertEquals(2, steps.size());
        assertEquals(Status.Skipped, steps.get(1).getActionResultsList().get(0).getStatus());
        assertNotNull(steps.get(1).getStartTime());
        assertNotNull(steps.get(1).getEndTime());
    }

    @Test
    void anExecutorThatDoesNotOpenStillStartsAndFinishesItsScenario() throws IOException {
        FullRecorder recorder = new FullRecorder();

        builder(new StubPlugin(true), "[]").listener(recorder)
                .scenario(scenario("one", "broken", "Ok")).build().run();

        assertEquals(List.of(
                "suiteStarted [one]",
                "scenarioStarted one",
                "scenarioFinished one Failed",
                "suiteFinished Failed"), recorder.events);
    }

    @Test
    void everyLevelHasStartEndAndADurationThatFitsInsideItsParent() throws IOException {
        RunResult result = builder(new StubPlugin(false), "[]")
                .scenario(scenario("one", "s", "Ok", "Fail", "Ok"))
                .scenario(scenario("two", "broken", "Ok")).build().run();

        SuiteResult suite = result.suite();
        assertTimed(suite.getStartTime(), suite.getEndTime(), suite.getDurationMs());
        long scenarios = 0;
        for (ScenarioResult scenario : suite.getScenarioResultsList()) {
            assertTimed(scenario.getStartTime(), scenario.getEndTime(), scenario.getDurationMs());
            assertTrue(scenario.getStartTime().compareTo(suite.getStartTime()) >= 0);
            assertTrue(scenario.getEndTime().compareTo(suite.getEndTime()) <= 0);
            scenarios += scenario.getDurationMs();
            long steps = 0;
            for (StepResult step : scenario.getStepResultsList()) {
                assertTimed(step.getStartTime(), step.getEndTime(), step.getDurationMs());
                assertTrue(step.getStartTime().compareTo(scenario.getStartTime()) >= 0);
                assertTrue(step.getEndTime().compareTo(scenario.getEndTime()) <= 0);
                steps += step.getDurationMs();
                for (com.equbik.dsat.api.results.ActionResult action : step.getActionResultsList()) {
                    assertTimed(action.getStartTime(), action.getEndTime(), action.getDurationMs());
                }
            }
            assertTrue(steps <= scenario.getDurationMs());
        }
        assertTrue(scenarios <= suite.getDurationMs());
    }

    private static void assertTimed(String start, String end, Long duration) {
        assertNotNull(start);
        assertNotNull(end);
        assertNotNull(duration);
        assertTrue(duration >= 0);
        assertTrue(start.compareTo(end) <= 0, start + " > " + end);
    }

    @Test
    void theJsonReportHasTheTimesAndDurationsOfEveryLevel() throws IOException {
        Path out = dir.resolve("out");

        builder(new StubPlugin(false), "[{\"type\": \"json\", \"output\": \""
                + out.toString().replace("\\", "\\\\") + "\"}]")
                .scenario(scenario("one", "s", "Ok")).build().run();

        JsonNode suite = report(out);
        JsonNode scenario = suite.get("scenarioResultsList").get(0);
        JsonNode step = scenario.get("stepResultsList").get(0);
        JsonNode action = step.get("actionResultsList").get(0);
        for (JsonNode node : List.of(suite, scenario, step, action)) {
            assertTrue(node.hasNonNull("startTime"), node.toString());
            assertTrue(node.hasNonNull("endTime"), node.toString());
            assertTrue(node.get("durationMs").asLong(-1) >= 0, node.toString());
        }
    }

    @Test
    void theJsonReportCanBeReadBackIntoTheResultClasses() throws IOException {
        Path out = dir.resolve("out");
        RunResult result = builder(new StubPlugin(false), "[{\"type\": \"json\", \"output\": \""
                + out.toString().replace("\\", "\\\\") + "\"}]")
                .scenario(scenario("one", "s", "Ok")).build().run();

        SuiteResult read = new ObjectMapper().readValue(
                out.resolve(result.suite().getSuiteName() + ".json").toFile(), SuiteResult.class);

        assertEquals(result.suite().getDurationMs(), read.getDurationMs());
        assertEquals(result.suite().getStartTime(), read.getStartTime());
    }

    @Test
    void theListenerGetsTheTemplateElementNotTheSubstitutedOne() throws IOException {
        Recorder recorder = new Recorder();

        builder(new StubPlugin(false), "[]").listener(recorder).scenario(scenario("one", "s", "Ok")).build().run();

        assertEquals("$V", recorder.elements.get(0).getValue());
    }

    @Test
    void aThrowingActionIsAFailedResultLikeAReturnedOneAndTheRestIsSkipped() throws IOException {
        FullRecorder recorder = new FullRecorder();

        RunResult result = builder(new StubPlugin(false), "[]").listener(recorder)
                .scenario(scenario("one", "s", "Ok", "Throw", "Ok"))
                .scenario(scenario("two", "s", "Ok")).build().run();

        assertEquals(Status.Failed, result.status());
        assertEquals(1, result.exitCode());
        assertEquals(List.of("suiteStarted [one, two]",
                "scenarioStarted one",
                "stepStarted one/st",
                "actionFinished e0 Success",
                "actionFinished e1 Failed",
                "actionFinished e2 Skipped",
                "stepFinished st Failed",
                "scenarioFinished one Failed",
                "scenarioStarted two",
                "stepStarted two/st",
                "actionFinished e0 Success",
                "stepFinished st Success",
                "scenarioFinished two Success",
                "suiteFinished Failed"), recorder.events);
        List<com.equbik.dsat.api.results.ActionResult> actions =
                result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList();
        assertEquals(3, actions.size());
        assertEquals(Status.Failed, actions.get(1).getStatus());
        assertEquals("it threw", actions.get(1).getExecutionContent().get("actionInfo"));
        assertEquals("java.lang.IllegalArgumentException", actions.get(1).getExecutionContent().get("exception"));
        assertEquals(Status.Skipped, actions.get(2).getStatus());
    }

    @Test
    void anAssertionErrorFromAnActionIsAFailedActionAndTheNextScenarioStillRuns() throws IOException {
        RunResult result = Dsat.builder().discovery(false).plugin(new StubPlugin(false))
                .action("stub", "Ok", ctx -> ActionResult.success())
                .action("stub", "Assert", ctx -> {
                    throw new AssertionError("expected 1 but was 2");
                })
                .env(env("[]"))
                .scenario(scenario("one", "s", "Ok", "Assert", "Ok"))
                .scenario(scenario("two", "s", "Ok")).build().run();

        assertEquals(1, result.exitCode());
        assertEquals(2, result.scenarioResults().size());
        List<com.equbik.dsat.api.results.ActionResult> actions =
                result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList();
        assertEquals(Status.Failed, actions.get(1).getStatus());
        assertEquals("expected 1 but was 2", actions.get(1).getExecutionContent().get("actionInfo"));
        assertEquals("java.lang.AssertionError", actions.get(1).getExecutionContent().get("exception"));
        assertEquals(Status.Skipped, actions.get(2).getStatus());
        assertEquals(Status.Success, result.scenarioResults().get(1).getStatus());
    }

    @Test
    void anOtherErrorEndsTheRunButTheReportShowsWhereItStopped() throws IOException {
        Recorder recorder = new Recorder();
        Dsat dsat = Dsat.builder().discovery(false).plugin(new StubPlugin(false))
                .action("stub", "Ok", ctx -> ActionResult.success())
                .action("stub", "Link", ctx -> {
                    throw new LinkageError("broken");
                })
                .env(env("[]")).listener(recorder)
                .scenario(scenario("one", "s", "Ok"))
                .scenario(scenario("two", "s", "Ok", "Link"))
                .scenario(scenario("three", "s", "Ok")).build();

        assertThrows(LinkageError.class, dsat::run);

        assertEquals(List.of("suiteStarted [one, two, three]",
                "actionFinished e0 Success",
                "scenarioFinished one Success",
                "actionFinished e0 Success",
                "scenarioFinished two Failed",
                "suiteFinished Failed"), recorder.events);
        assertEquals(2, recorder.suite.getScenarioResultsList().size());
    }

    @Test
    void aThrowingActionWithoutAMessageIsNamedByItsClass() throws IOException {
        RunResult result = Dsat.builder().discovery(false).plugin(new StubPlugin(false))
                .action("stub", "Npe", ctx -> {
                    throw new IllegalStateException();
                })
                .env(env("[]")).scenario(scenario("one", "s", "Npe")).build().run();

        com.equbik.dsat.api.results.ActionResult action =
                result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList().get(0);
        assertEquals("java.lang.IllegalStateException", action.getExecutionContent().get("actionInfo"));
    }

    @Test
    void aScenarioAbortedBeforeAnActionRunsIsReportedAsFailedAndTheNextOneStillRuns() throws IOException {
        Recorder recorder = new Recorder();

        RunResult result = builder(new StubPlugin(false), "[]").listener(recorder)
                .scenario(scenario("one", "s", "Ok", "BadRef", "Ok"))
                .scenario(scenario("two", "s", "Ok")).build().run();

        assertEquals(Status.Failed, result.status());
        assertEquals(1, result.exitCode());
        assertEquals(List.of("suiteStarted [one, two]",
                "actionFinished e0 Success",
                "actionFinished e1 Failed",
                "actionFinished e2 Skipped",
                "scenarioFinished one Failed",
                "actionFinished e0 Success",
                "scenarioFinished two Success",
                "suiteFinished Failed"), recorder.events);
        List<com.equbik.dsat.api.results.ActionResult> actions =
                result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList();
        assertEquals(3, actions.size());
        assertEquals(Status.Failed, actions.get(1).getStatus());
        assertEquals(Status.Skipped, actions.get(2).getStatus());
        assertEquals("com.equbik.dsat.core.perform.exceptions.ElementActionException",
                actions.get(1).getExecutionContent().get("exception"));
    }

    @Test
    void everyActionResultNamesItsElementAndAction() throws IOException {
        RunResult result = builder(new StubPlugin(false), "[]")
                .scenario(scenario("one", "s", "Ok", "BadRef", "Ok")).build().run();

        List<com.equbik.dsat.api.results.ActionResult> actions =
                result.scenarioResults().get(0).getStepResultsList().get(0).getActionResultsList();
        assertEquals(List.of("e0", "e1", "e2"), actions.stream().map(a -> a.getElementName()).toList());
        assertEquals(List.of("Ok", "BadRef", "Ok"), actions.stream().map(a -> a.getActionName()).toList());
        assertEquals(List.of(Status.Success, Status.Failed, Status.Skipped),
                actions.stream().map(a -> a.getStatus()).toList());
    }

    @Test
    void theJsonReportCarriesTheElementAndActionNames() throws IOException {
        Path out = dir.resolve("named");

        builder(new StubPlugin(false), "[{\"type\": \"json\", \"output\": \""
                + out.toString().replace("\\", "\\\\") + "\"}]")
                .scenario(scenario("one", "s", "Ok")).build().run();

        JsonNode action = report(out).get("scenarioResultsList").get(0).get("stepResultsList").get(0)
                .get("actionResultsList").get(0);
        assertEquals("e0", action.get("elementName").asText());
        assertEquals("Ok", action.get("actionName").asText());
    }

    @Test
    void theJsonReportIsWrittenWhenAScenarioThrows() throws IOException {
        Path out = dir.resolve("out");

        RunResult result = builder(new StubPlugin(false), "[{\"type\": \"json\", \"output\": \""
                + out.toString().replace("\\", "\\\\") + "\"}]")
                .scenario(scenario("one", "s", "BadRef")).build().run();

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
