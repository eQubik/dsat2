package com.equbik.framework.adapters;

import com.equbik.ExampleFiles;
import com.equbik.framework.adapters.csv.CsvElementSource;
import com.equbik.framework.models.element_model.Element;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The index of the rows read by an element source: per-step lookup as before. A name that is not found
 * is reported by the planner (B4), see ScenarioPlannerTest.
 **/
class ElementIndexTest {

    private static Element element(String scenario, String step, String name) {
        return new Element(1, scenario, step, name, "m", "ClickElement", "", "", "");
    }

    @Test
    void findsAnElementByScenarioStepAndName() {
        Element wanted = element("s", "st", "a");
        ElementIndex index = new ElementIndex(List.of(element("s", "st", "b"), wanted));

        assertSame(wanted, index.find("s", "st", "a").orElseThrow());
        assertTrue(index.find("s", "st", "missing").isEmpty());
    }

    @Test
    void firstMatchWins() {
        Element first = new Element(1, "s", "st", "a", "first", "ClickElement", "", "", "");
        Element second = new Element(2, "s", "st", "a", "second", "ClickElement", "", "", "");
        ElementIndex index = new ElementIndex(List.of(first, second));

        assertSame(first, index.find("s", "st", "a").orElseThrow());
    }

    @Test
    void otherScenariosAndStepsAreIgnored() {
        ElementIndex index = new ElementIndex(List.of(element("other", "st", "a"), element("s", "other", "a")));

        assertTrue(index.find("s", "st", "a").isEmpty());
    }

    @Test
    void definedNamesListsTheNamesOfOneStepOnce() {
        ElementIndex index = new ElementIndex(List.of(element("s", "st", "a"), element("s", "st", "b"),
                element("s", "st", "a"), element("s", "other", "typo")));

        assertEquals(List.of("a", "b"), index.definedNames("s", "st"));
    }

    @Test
    void rowsWithMissingScenarioOrStepAreIgnoredNotFatal() {
        ElementIndex index = new ElementIndex(List.of(element(null, "st", "a"), element("s", null, "a"),
                element("s", "st", "a")));

        assertTrue(index.find("s", "st", "a").isPresent());
        assertEquals(List.of("a"), index.definedNames("s", "st"));
    }

    @Test
    void exampleApiScenarioIsolatesItsSteps() {
        ElementIndex index = new ElementIndex(new CsvElementSource(ExampleFiles.path("elements.csv").toString()).load());

        // list_users exists in step "admin" too (id 20); the "users" step must not pick it up
        assertEquals(10, index.find("example_api", "users", "list_users").orElseThrow().getId());
        assertEquals(20, index.find("example_api", "admin", "list_users").orElseThrow().getId());
    }

}
