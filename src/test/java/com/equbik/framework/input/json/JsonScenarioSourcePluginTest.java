package com.equbik.framework.input.json;

import com.equbik.dsat.api.ElementRef;
import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.InputRef;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.framework.models.element_model.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The built-in JSON scenario source: one file is one scenario, a step item is a name or an inline element.
 **/
class JsonScenarioSourcePluginTest {

    @TempDir
    Path dir;

    private final JsonScenarioSourcePlugin plugin = new JsonScenarioSourcePlugin();

    private ScenarioDefinition load(String json) throws IOException {
        Path file = dir.resolve("s.json");
        Files.writeString(file, json);
        List<ScenarioDefinition> loaded = plugin.load(new InputRef(file.toString()));
        assertEquals(1, loaded.size());
        return loaded.get(0);
    }

    private IllegalArgumentException rejected(String json) throws IOException {
        Path file = dir.resolve("bad.json");
        Files.writeString(file, json);
        return assertThrows(IllegalArgumentException.class, () -> plugin.load(new InputRef(file.toString())));
    }

    @Test
    void supportsJsonByExtensionOrByExplicitType() {
        assertTrue(plugin.supports(new InputRef("a/b/scenario.JSON")));
        assertTrue(plugin.supports(new InputRef("json", "scenario.txt", null)));
        assertFalse(plugin.supports(new InputRef("scenario.yml")));
        assertEquals("json", plugin.type());
    }

    @Test
    void readsTheFieldsOfAScenario() throws IOException {
        ScenarioDefinition scenario = load("""
                {
                  "name": "scn", "description": "d", "executor": {"name": "chrome"},
                  "variables": {"$A": "1"}, "depends_on": ["other"], "tags": ["smoke"],
                  "steps": [
                    {"step_name": "one", "elements": ["a", "b"], "variables": {"$B": "2"}},
                    {"name": "two", "elements": ["c"]}
                  ]
                }""");

        assertEquals("scn", scenario.name());
        assertEquals("d", scenario.description());
        assertEquals("chrome", scenario.executor().name());
        assertEquals("1", scenario.variables().get("$A"));
        assertEquals(List.of("other"), scenario.dependsOn());
        assertTrue(scenario.tags().contains("smoke"));
        assertEquals(List.of("one", "two"), scenario.steps().stream().map(s -> s.name()).toList());
        assertEquals(List.of(new ElementRef("a"), new ElementRef("b")), scenario.steps().get(0).items());
        assertEquals("2", scenario.steps().get(0).variables().get("$B"));
        assertTrue(scenario.origin().location().endsWith("s.json"));
        assertEquals(1, scenario.origin().line());
    }

    @Test
    void anOmittedExecutorIsLeftToThePlanner() throws IOException {
        assertNull(load("{\"name\":\"scn\",\"steps\":[]}").executor().name());
    }

    @Test
    void aStepItemCanBeAnInlineElement() throws IOException {
        ScenarioDefinition scenario = load("""
                {"name": "scn", "steps": [{"step_name": "st", "elements": ["ref", {
                  "id": 7, "name": "open", "action": "GETRequest", "marker": "/x", "value": "v",
                  "related_element": "3", "attributes": {"k": "v"}}]}]}""");

        InlineElement inline = (InlineElement) scenario.steps().get(0).items().get(1);
        Element element = inline.element();
        assertEquals(7, element.getId());
        assertEquals("open", inline.name());
        assertEquals("GETRequest", element.getActionType());
        assertEquals("/x", element.getMarker());
        assertEquals("", element.getCode());
        assertEquals("v", element.getValue());
        assertEquals("3", element.getRelatedElement());
        assertEquals("v", element.attribute("k").orElseThrow());
    }

    @Test
    void scenarioLevelInlineElementsAreKept() throws IOException {
        ScenarioDefinition scenario = load("""
                {"name": "scn", "elements": [{"name": "shared", "action": "GETRequest"}], "steps": []}""");

        assertEquals(1, scenario.elements().size());
        assertEquals("shared", scenario.elements().get(0).name());
        assertNull(scenario.elements().get(0).element().getRelatedElement());
    }

    @Test
    void remoteExecutorIsRejectedWithTheOldHint() throws IOException {
        IllegalArgumentException e = rejected(
                "{\"name\":\"n\",\"executor\":{\"name\":\"chrome\",\"remote\":true},\"steps\":[]}");

        assertTrue(e.getMessage().contains("executor.remote is not supported"), e.getMessage());
        assertTrue(e.getMessage().contains("scenario 'n'"), e.getMessage());
    }

    @Test
    void unknownPropertiesFail() throws IOException {
        assertTrue(rejected("{\"name\":\"n\",\"stepz\":[]}").getMessage().contains("unknown property 'stepz'"));
        assertTrue(rejected("{\"name\":\"n\",\"steps\":[{\"step_name\":\"s\",\"elements\":[{\"nme\":\"x\"}]}]}")
                .getMessage().contains("unknown property 'nme'"));
    }

    @Test
    void malformedInputFailsWithAReadableMessage() throws IOException {
        assertTrue(rejected("[1]").getMessage().contains("must be a JSON object"));
        assertTrue(rejected("{\"name\":").getMessage().contains("can't read the scenario"));
        assertTrue(rejected("{\"name\":\"n\",\"steps\":{}}").getMessage().contains("steps must be an array"));
        assertTrue(rejected("{\"name\":\"n\",\"steps\":[{\"step_name\":\"s\",\"elements\":[5]}]}")
                .getMessage().contains("a name or an object"));
        assertTrue(rejected("{\"name\":\"n\",\"steps\":[{\"step_name\":\"s\",\"elements\":[{\"id\":\"x\"}]}]}")
                .getMessage().contains("id must be an integer"));
    }

    @Test
    void aMissingFileFailsWithAReadableMessage() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> plugin.load(new InputRef(dir.resolve("none.json").toString())));

        assertTrue(e.getMessage().contains("can't read the scenario"), e.getMessage());
    }

}
