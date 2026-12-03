package com.equbik.framework.reports;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.ReportConfig;
import com.equbik.dsat.api.ReporterPlugin;
import com.equbik.dsat.api.RunListener;
import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.output_models.ScenarioResult;
import com.equbik.framework.models.output_models.StepResult;
import com.equbik.framework.models.output_models.ActionResult;
import com.equbik.framework.models.output_models.SuiteResult;
import com.equbik.framework.services.JSONParser;
import com.equbik.framework.services.StatusRollUp;
import com.equbik.framework.services.dictionaries.Status;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReporterRegistryTest {

    @TempDir
    Path dir;

    private static Environment environment(String json) {
        return JSONParser.parseEnvironment(json);
    }

    private static ReportConfig capture(ReporterRegistry registry, String reports, Map<String, String> variables,
                                        List<ReportConfig> seen) {
        registry.register(new ReporterPlugin() {
            @Override
            public String type() {
                return "probe";
            }

            @Override
            public RunListener create(ReportConfig config) {
                seen.add(config);
                return RunListener.none();
            }
        });
        registry.create(environment("{\"reports\": " + reports + "}"), variables::get);
        return seen.get(0);
    }

    @Test
    void withoutAReportsSectionTheBuiltInJsonReportIsCreated() {
        List<RunListener> listeners = ReporterRegistry.builtIn().create(environment("{}"));

        assertEquals(1, listeners.size());
        assertInstanceOf(JsonRunListener.class, listeners.get(0));
    }

    @Test
    void anEmptyReportsSectionSwitchesTheReportsOff() {
        assertTrue(ReporterRegistry.builtIn().create(environment("{\"reports\": []}")).isEmpty());
    }

    @Test
    void severalReportersRunSideBySideInTheOrderGiven() {
        List<RunListener> listeners = ReporterRegistry.builtIn().create(
                environment("{\"reports\": [{\"type\": \"json\"}, {\"type\": \"JSON\", \"output\": \"x\"}]}"));

        assertEquals(2, listeners.size());
    }

    @Test
    void aMissingOrUnknownTypeIsReportedWithTheKnownOnes() {
        ReporterRegistry registry = ReporterRegistry.builtIn();

        DsatException none = assertThrows(DsatException.class,
                () -> registry.create(environment("{\"reports\": [{\"output\": \"x\"}]}")));
        assertTrue(none.getMessage().contains("Report 1 of the environment has no type"), none.getMessage());

        DsatException unknown = assertThrows(DsatException.class,
                () -> registry.create(environment("{\"reports\": [{\"type\": \"json\"}, {\"type\": \"allure\"}]}")));
        assertTrue(unknown.getMessage().contains("Report 2 of the environment has type 'allure' with no plug-in. "
                + "Known types: [json]"), unknown.getMessage());
    }

    @Test
    void anUnknownPropertyOfTheJsonReportFails() {
        DsatException e = assertThrows(DsatException.class, () -> ReporterRegistry.builtIn()
                .create(environment("{\"reports\": [{\"type\": \"json\", \"outptu\": \"x\"}]}")));

        assertTrue(e.getMessage().contains("Report 'json' config is not valid"), e.getMessage());
    }

    @Test
    void aTypeIsUniqueAmongTheReporters() {
        ReporterRegistry registry = ReporterRegistry.builtIn();

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> registry.register(new JsonReporterPlugin()));
        assertTrue(e.getMessage().contains("Reporter type 'json' is registered twice"), e.getMessage());
    }

    @Test
    void envPlaceholdersAreResolvedInTextValuesBeforeThePlugInSeesThem() {
        ReportConfig config = capture(new ReporterRegistry(),
                "[{\"type\": \"probe\", \"url\": \"http://tms\", \"token\": \"t-${env:TOKEN}\", \"n\": 3}]",
                Map.of("TOKEN", "secret"), new java.util.ArrayList<>());

        assertEquals("probe", config.type());
        assertEquals("http://tms", config.get("url"));
        assertEquals("t-secret", config.get("token"));
        assertEquals("3", config.get("n"));
        assertNull(config.get("missing"));
    }

    @Test
    void aMissingEnvironmentVariableFailsNamingTheReport() {
        DsatException e = assertThrows(DsatException.class, () -> capture(new ReporterRegistry(),
                "[{\"type\": \"probe\", \"token\": \"${env:TOKEN}\"}]", Map.of(), new java.util.ArrayList<>()));

        assertTrue(e.getMessage().contains("Report 'probe': can't resolve ${env:TOKEN}"), e.getMessage());
    }

    @Test
    void theJsonListenerWritesTheSuiteWithTheRolledUpStatus() throws IOException {
        Path out = dir.resolve("nested").resolve("results");
        ActionResult ok = new ActionResult().standard(Status.Success, "");
        ActionResult skipped = new ActionResult().standard(Status.Skipped, "");
        StepResult step = new StepResult("st", new LinkedList<>(List.of(ok, skipped)));
        SuiteResult suite = new SuiteResult("suite-1", new LinkedList<>(
                List.of(new ScenarioResult("sc", new LinkedList<>(List.of(step))))));

        new JsonRunListener(out.toString()).suiteFinished(suite);

        JsonNode written = new ObjectMapper().readTree(out.resolve("suite-1.json").toFile());
        assertEquals("Success", written.get("status").asText());
        assertEquals("Success", written.get("scenarioResultsList").get(0).get("stepResultsList").get(0)
                .get("status").asText());
    }

    @Test
    void theRollUpIsFailedThenSuccessThenSkippedThenNull() {
        assertEquals(Status.Failed, StatusRollUp.of(List.of(Status.Success, Status.Skipped, Status.Failed)));
        assertEquals(Status.Success, StatusRollUp.of(List.of(Status.Skipped, Status.Success)));
        assertEquals(Status.Skipped, StatusRollUp.of(List.of(Status.Skipped)));
        assertEquals(Status.Null, StatusRollUp.of(List.of()));
        assertEquals(Status.Null, StatusRollUp.of(null));
        assertEquals(Status.Null, new SuiteResult().getStatus());
    }

}
