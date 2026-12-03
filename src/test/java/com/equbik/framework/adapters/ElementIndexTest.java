package com.equbik.framework.adapters;

import com.equbik.ExampleFiles;
import com.equbik.framework.adapters.csv.CsvElementSource;
import com.equbik.framework.adapters.exceptions.AdapterException;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.models.input_models.Step;
import com.equbik.framework.services.JSONParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Characterisation of the single core indexer: per-step filtering as before, unmatched names now fail (B4).
 **/
class ElementIndexTest {

    private static Element element(String scenario, String step, String name) {
        return new Element(1, scenario, step, name, "m", "ClickElement", "", "", "");
    }

    private static Scenario scenario(String name, Step... steps) {
        return new Scenario("", name, new Scenario.Executor("e", null), List.of(steps));
    }

    private static Step step(String name, String... elements) {
        return new Step(name, List.of(elements), Map.of());
    }

    private static List<String> names(List<Element> elements) {
        return elements.stream().map(Element::getName).toList();
    }

    @Test
    void stepElementsFollowTheOrderOfTheStepList() {
        ElementIndex index = new ElementIndex(List.of(
                element("s", "st", "a"), element("s", "st", "b"), element("s", "st", "c")));

        Adapter result = index.forScenario(scenario("s", step("st", "c", "a", "b")));

        assertEquals(List.of("c", "a", "b"), names(result.stepElements().get("st")));
    }

    @Test
    void firstMatchWinsAndTheSameElementCanRepeat() {
        Element first = new Element(1, "s", "st", "a", "first", "ClickElement", "", "", "");
        Element second = new Element(2, "s", "st", "a", "second", "ClickElement", "", "", "");
        ElementIndex index = new ElementIndex(List.of(first, second));

        List<Element> result = index.forScenario(scenario("s", step("st", "a", "a"))).stepElements().get("st");

        assertEquals(2, result.size());
        assertSame(first, result.get(0));
        assertSame(first, result.get(1));
    }

    @Test
    void otherScenariosAndStepsAreIgnored() {
        ElementIndex index = new ElementIndex(List.of(
                element("other", "st", "a"), element("s", "other", "a"), element("s", "st", "a")));

        List<Element> result = index.forScenario(scenario("s", step("st", "a"))).stepElements().get("st");

        assertEquals(1, result.size());
        assertEquals("s", result.get(0).getScenario());
        assertEquals("st", result.get(0).getStep());
    }

    @Test
    void anUnmatchedNameFailsAndNamesScenarioStepAndWhatIsDefined() {
        ElementIndex index = new ElementIndex(List.of(element("s", "st", "a"), element("s", "st", "b"),
                element("s", "other", "typo")));

        AdapterException e = assertThrows(AdapterException.class,
                () -> index.forScenario(scenario("s", step("st", "a", "typo"))));

        assertTrue(e.getMessage().contains("scenario 's'"), e.getMessage());
        assertTrue(e.getMessage().contains("step 'st'"), e.getMessage());
        assertTrue(e.getMessage().contains("no element named 'typo'"), e.getMessage());
        assertTrue(e.getMessage().contains("[a, b]"), e.getMessage());
    }

    @Test
    void everyUnmatchedNameIsReportedAtOnce() {
        ElementIndex index = new ElementIndex(List.of(element("s", "one", "a")));

        AdapterException e = assertThrows(AdapterException.class,
                () -> index.forScenario(scenario("s", step("one", "x", "a"), step("two", "y"))));

        assertTrue(e.getMessage().contains("'x'") && e.getMessage().contains("'y'"), e.getMessage());
    }

    @Test
    void aStepWithoutAnElementsListFails() {
        ElementIndex index = new ElementIndex(List.of());
        Scenario noElements = scenario("s", new Step("st", null, Map.of()));

        AdapterException e = assertThrows(AdapterException.class, () -> index.forScenario(noElements));

        assertTrue(e.getMessage().contains("step 'st' has no elements list"), e.getMessage());
    }

    @Test
    void rowsWithMissingScenarioOrStepAreIgnoredNotFatal() {
        ElementIndex index = new ElementIndex(List.of(element(null, "st", "a"), element("s", null, "a"),
                element("s", "st", "a")));

        assertEquals(1, index.forScenario(scenario("s", step("st", "a"))).stepElements().get("st").size());
    }

    @Test
    void exampleUiScenarioIsGroupedByStep() {
        Scenario scenario = JSONParser.parseScenario(ExampleFiles.read("scenario_ui.json"));
        ElementIndex index = new ElementIndex(new CsvElementSource(ExampleFiles.path("elements.csv").toString()).load());

        Map<String, List<Element>> byStep = index.forScenario(scenario).stepElements();

        assertEquals(List.of("search", "results"), List.copyOf(byStep.keySet()));
        assertEquals(List.of("open_search", "type_query", "pause"), names(byStep.get("search")));
        assertEquals(List.of("result_link", "read_title"), names(byStep.get("results")));
    }

    @Test
    void exampleApiScenarioIsolatesItsSteps() {
        Scenario scenario = JSONParser.parseScenario(ExampleFiles.read("scenario_api.json"));
        ElementIndex index = new ElementIndex(new CsvElementSource(ExampleFiles.path("elements.csv").toString()).load());

        List<Element> users = index.forScenario(scenario).stepElements().get("users");

        assertEquals(List.of("list_users", "create_user", "get_created", "update_user", "delete_created", "list_users"), names(users));
        // list_users exists in step "admin" too (id 20); the "users" step must not pick it up
        assertEquals(10, users.get(5).getId());
    }

}
