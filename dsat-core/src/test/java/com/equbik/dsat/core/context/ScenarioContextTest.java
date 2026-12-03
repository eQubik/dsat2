package com.equbik.dsat.core.context;

import com.equbik.dsat.api.ElementData;
import com.equbik.dsat.api.ScenarioContext;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ScenarioContextTest {

    private final DefaultSuiteContext suite = new DefaultSuiteContext();
    private final ScenarioContext scenario = new DefaultScenarioContext(suite);

    @Test
    void storesAndReadsATypedValue() {
        scenario.put("element.11.id", 42);

        assertEquals(Optional.of(42), scenario.get("element.11.id", Integer.class));
    }

    @Test
    void missingKeyIsEmpty() {
        assertEquals(Optional.empty(), scenario.get("nothing", String.class));
    }

    @Test
    void wrongTypeIsEmptyAndNotAnException() {
        scenario.put("k", "text");

        assertEquals(Optional.empty(), scenario.get("k", Integer.class));
    }

    @Test
    void nullValueRemovesTheKey() {
        scenario.put("k", "text");

        scenario.put("k", null);

        assertEquals(Optional.empty(), scenario.get("k", String.class));
    }

    @Test
    void scenariosDoNotShareData() {
        ScenarioContext other = new DefaultScenarioContext(suite);

        scenario.put("k", "mine");

        assertEquals(Optional.empty(), other.get("k", String.class));
    }

    @Test
    void scenariosOfASuiteShareTheSuiteContextOnly() {
        ScenarioContext other = new DefaultScenarioContext(suite);

        scenario.suite().put("token", "abc");

        assertSame(suite, scenario.suite());
        assertEquals(Optional.of("abc"), other.suite().get("token", String.class));
        assertEquals(Optional.empty(), other.get("token", String.class));
    }

    @Test
    void suiteContextHasTheSameTypedSemantics() {
        suite.put("n", 1);

        assertEquals(Optional.of(1), suite.get("n", Integer.class));
        assertEquals(Optional.empty(), suite.get("n", String.class));
        suite.put("n", null);
        assertEquals(Optional.empty(), suite.get("n", Integer.class));
    }

    @Test
    void elementDataKeysAreStable() {
        assertEquals("element.11.id", ElementData.key(11, ElementData.ID));
        assertEquals("element.a.value", ElementData.key("a", ElementData.VALUE));
    }

}
