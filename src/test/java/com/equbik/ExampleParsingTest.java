package com.equbik;

import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.services.JSONParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards the committed example: it must parse with the current JSON models.
 **/
class ExampleParsingTest {

    @Test
    void environmentParses() {
        Environment environment = JSONParser.parseEnvironment(ExampleFiles.read("env.json"));

        assertNotNull(environment);
        assertEquals("csv", environment.getAdapter().getType());
        assertEquals("src/test/resources/example/elements.csv",
                environment.getAdapter().getRaw().get("adapter_path").asText());
        assertEquals("selenium", environment.getExecutor().get("selenium").getType());
        assertEquals("restassured", environment.getExecutor().get("restassured").getType());
        assertEquals("http://localhost:8080",
                environment.getExecutor().get("restassured").getRaw().get("base_url").asText());
    }

    @Test
    void scenariosParse() {
        Scenario ui = JSONParser.parseScenario(ExampleFiles.read("scenario_ui.json"));
        Scenario api = JSONParser.parseScenario(ExampleFiles.read("scenario_api.json"));

        assertNotNull(ui);
        assertEquals("example_ui", ui.getName());
        assertEquals("selenium", ui.getExecutor().getName());
        assertEquals(List.of("search", "results"), ui.getSteps().stream().map(s -> s.getStepName()).toList());
        assertEquals("dsat", ui.getSteps().get(0).getVariables().get("$QUERY"));
        assertNotNull(api);
        assertEquals("restassured", api.getExecutor().getName());
    }

    @Test
    void adapterPathInTheExampleEnvironmentExistsRelativeToTheProjectRoot() {
        Environment environment = JSONParser.parseEnvironment(ExampleFiles.read("env.json"));

        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of(
                environment.getAdapter().getRaw().get("adapter_path").asText())));
    }

}
