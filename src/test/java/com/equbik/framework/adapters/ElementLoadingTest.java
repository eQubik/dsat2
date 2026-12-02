package com.equbik.framework.adapters;

import com.equbik.ExampleFiles;
import com.equbik.framework.adapters.csv.AdapterCSV;
import com.equbik.framework.adapters.csv.MapCSVElements;
import com.equbik.framework.adapters.exceptions.AdapterException;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.models.input_models.Step;
import com.equbik.framework.services.JSONParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Characterisation of the current CSV loading and element-per-step filtering.
 **/
class ElementLoadingTest {

    private static final String HEADER = "id,scenario,step,name,marker,action_type,code,value,related_element\n";

    @TempDir
    Path tmp;

    private List<Element> load(String csvBody) throws IOException {
        Path file = tmp.resolve("elements.csv");
        Files.writeString(file, HEADER + csvBody);
        return new MapCSVElements(file.toString()).elementsList();
    }

    private static Element element(String scenario, String step, String name) {
        return new Element(1, scenario, step, name, "m", new Element.Action("ClickElement", 1), "", "", "");
    }

    @Test
    void csvLoadingMapsEveryPositionalColumn() {
        List<Element> elements = new MapCSVElements(ExampleFiles.path("elements.csv").toString()).elementsList();

        assertEquals(11, elements.size());
        Element typeQuery = elements.get(1);
        assertEquals(2, typeQuery.getId());
        assertEquals("example_ui", typeQuery.getScenario());
        assertEquals("search", typeQuery.getStep());
        assertEquals("type_query", typeQuery.getName());
        assertEquals("//input[@name='q']", typeQuery.getMarker());
        assertEquals("SendKeys", typeQuery.getActionType().getActionName());
        assertEquals(2, typeQuery.getActionType().getActionType());
        assertEquals("$QUERY", typeQuery.getValue());
    }

    @Test
    void csvLoadingKeepsQuotedJsonBodyInCode() {
        List<Element> elements = new MapCSVElements(ExampleFiles.path("elements.csv").toString()).elementsList();

        Element create = elements.get(6);
        assertEquals("create_user", create.getName());
        assertEquals("{\"username\": \"$USERNAME\"}", create.getCode());
        assertEquals("POSTRequest", create.getActionType().getActionName());
    }

    @Test
    void csvLoadingKeepsMultiLineCode() throws IOException {
        List<Element> elements = load("1,s,st,e,/p,119,\"{\n  \"\"a\"\": 1\n}\",,\n");

        assertEquals("{\n  \"a\": 1\n}", elements.get(0).getCode());
    }

    @Test
    void emptyFieldsAreEmptyStringsNotNull() {
        List<Element> elements = new MapCSVElements(ExampleFiles.path("elements.csv").toString()).elementsList();

        Element first = elements.get(0);
        assertEquals("", first.getCode());
        assertEquals("", first.getValue());
        assertEquals("", first.getRelatedElement());
        assertEquals("11", elements.get(7).getRelatedElement());
    }

    @Test
    void numericCodesAreMappedToActionNames() throws IOException {
        List<Element> elements = load("""
                1,s,st,a,m,1,,,
                2,s,st,b,m,7,,,
                3,s,st,c,m,12,,,
                4,s,st,d,m,118,,,
                5,s,st,e,m,120,,,
                6,s,st,f,m,124,,,
                """);

        assertEquals(List.of("ClickElement", "GetSimpleText", "ClickElement", "GETRequest", "GETRequest", "SetGlobalHeader"),
                elements.stream().map(e -> e.getActionType().getActionName()).toList());
        assertEquals(List.of(1, 7, 12, 118, 120, 124),
                elements.stream().map(e -> e.getActionType().getActionType()).toList());
    }

    @Test
    void unknownCodeGivesNullActionName() throws IOException {
        List<Element> elements = load("1,s,st,a,m,999,,,\n");

        assertNull(elements.get(0).getActionType().getActionName());
        assertEquals(999, elements.get(0).getActionType().getActionType());
    }

    @Test
    void missingFileIsAnAdapterException() {
        MapCSVElements missing = new MapCSVElements(tmp.resolve("nope.csv").toString());

        assertThrows(AdapterException.class, missing::elementsList);
    }

    @Test
    void stepElementsFollowTheOrderOfTheStepList() {
        ElementsPerStep filter = new ElementsPerStep(List.of(
                element("s", "st", "a"), element("s", "st", "b"), element("s", "st", "c")));

        List<Element> result = filter.getStepElements("s", new Step("st", List.of("c", "a", "b"), Map.of()));

        assertEquals(List.of("c", "a", "b"), names(result));
    }

    @Test
    void unmatchedNamesAreSilentlyDropped() {
        ElementsPerStep filter = new ElementsPerStep(List.of(element("s", "st", "a")));

        List<Element> result = filter.getStepElements("s", new Step("st", List.of("a", "typo", "a"), Map.of()));

        assertEquals(List.of("a", "a"), names(result));
    }

    @Test
    void firstMatchWinsAndTheSameElementCanRepeat() {
        Element first = new Element(1, "s", "st", "a", "first", new Element.Action("ClickElement", 1), "", "", "");
        Element second = new Element(2, "s", "st", "a", "second", new Element.Action("ClickElement", 1), "", "", "");
        ElementsPerStep filter = new ElementsPerStep(List.of(first, second));

        List<Element> result = filter.getStepElements("s", new Step("st", List.of("a", "a"), Map.of()));

        assertEquals(2, result.size());
        assertSame(first, result.get(0));
        assertSame(first, result.get(1));
    }

    @Test
    void otherScenariosAndStepsAreIgnored() {
        ElementsPerStep filter = new ElementsPerStep(List.of(
                element("other", "st", "a"), element("s", "other", "a"), element("s", "st", "a")));

        List<Element> result = filter.getStepElements("s", new Step("st", List.of("a"), Map.of()));

        assertEquals(1, result.size());
        assertEquals("s", result.get(0).getScenario());
        assertEquals("st", result.get(0).getStep());
    }

    @Test
    void csvAdapterGroupsExampleUiScenarioByStep() {
        Scenario scenario = JSONParser.parseScenario(ExampleFiles.read("scenario_ui.json"));
        MapCSVElements config = new MapCSVElements(ExampleFiles.path("elements.csv").toString());

        Map<String, List<Element>> byStep = new AdapterCSV(scenario, config).getStepElements();

        assertEquals(List.of("search", "results"), List.copyOf(byStep.keySet()));
        assertEquals(List.of("open_search", "type_query", "pause"), names(byStep.get("search")));
        assertEquals(List.of("result_link", "read_title"), names(byStep.get("results")));
    }

    @Test
    void csvAdapterIsolatesStepsOfTheExampleApiScenario() {
        Scenario scenario = JSONParser.parseScenario(ExampleFiles.read("scenario_api.json"));
        MapCSVElements config = new MapCSVElements(ExampleFiles.path("elements.csv").toString());

        Map<String, List<Element>> byStep = new AdapterCSV(scenario, config).getStepElements();

        List<Element> users = byStep.get("users");
        assertEquals(List.of("list_users", "create_user", "get_created", "update_user", "delete_created", "list_users"), names(users));
        // list_users exists in step "admin" too (id 20); the "users" step must not pick it up
        assertEquals(10, users.get(5).getId());
    }

    private static List<String> names(List<Element> elements) {
        return elements.stream().map(Element::getName).toList();
    }

}
