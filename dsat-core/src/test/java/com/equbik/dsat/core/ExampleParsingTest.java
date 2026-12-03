package com.equbik.dsat.core;

import com.equbik.dsat.api.InputRef;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.ScenarioSourcePlugin;
import com.equbik.dsat.core.input.json.JsonScenarioSourcePlugin;
import com.equbik.dsat.core.models.input_models.Environment;
import com.equbik.dsat.core.services.JSONParser;
import com.equbik.dsat.testing.ExampleFiles;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards the committed example: it must parse with the current models.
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
        ScenarioSourcePlugin json = new JsonScenarioSourcePlugin();
        ScenarioDefinition ui = json.load(new InputRef(ExampleFiles.path("scenario_ui.json").toString())).get(0);
        ScenarioDefinition api = json.load(new InputRef(ExampleFiles.path("scenario_api.json").toString())).get(0);

        assertEquals("example_ui", ui.name());
        assertEquals("selenium", ui.executor().name());
        assertEquals(List.of("search", "results"), ui.steps().stream().map(s -> s.name()).toList());
        assertEquals("dsat", ui.steps().get(0).variables().get("$QUERY"));
        assertEquals("restassured", api.executor().name());
    }

    @Test
    void adapterPathInTheExampleEnvironmentExistsRelativeToTheProjectRoot() {
        Environment environment = JSONParser.parseEnvironment(ExampleFiles.read("env.json"));

        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of(
                environment.getAdapter().getRaw().get("adapter_path").asText())));
    }

}
