package com.equbik.framework.perform;

import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.adapters.Adapter;
import com.equbik.framework.context.DefaultScenarioContext;
import com.equbik.framework.context.DefaultSuiteContext;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.models.input_models.Step;
import com.equbik.framework.perform.exceptions.StepActionException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The executor session is closed when the scenario ends, however it ends.
 **/
class ScenarioCloseTest {

    private static class CountingSession extends StubExecution {
        int closed;
        private final RuntimeException onClose;

        CountingSession(RuntimeException onClose) {
            super("stub");
            this.onClose = onClose;
        }

        @Override
        public void close() {
            closed++;
            if (onClose != null) {
                throw onClose;
            }
        }
    }

    private static ScenarioContext context() {
        return new DefaultScenarioContext(new DefaultSuiteContext());
    }

    private static Scenario scenario(String... stepNames) {
        List<Step> steps = java.util.Arrays.stream(stepNames)
                .map(name -> new Step(name, List.of(), Map.of())).toList();
        return new Scenario("d", "scn", new Scenario.Executor("stub", null), steps);
    }

    @Test
    void sessionIsClosedOnceAfterASuccessfulScenario() {
        CountingSession session = new CountingSession(null);
        ScenarioActionPerform perform = new ScenarioActionPerform(session, Map::of, scenario(), context());

        perform.startScenario();

        assertEquals(1, session.closed);
        assertEquals("scn", perform.getScenarioResult().getScenarioName());
    }

    @Test
    void sessionIsClosedWhenAStepFailsAndTheExceptionStillPropagates() {
        CountingSession session = new CountingSession(null);
        Adapter adapter = () -> Map.of("st", List.of());
        ScenarioActionPerform perform = new ScenarioActionPerform(session, adapter, scenario("st"), context());

        assertThrows(StepActionException.class, perform::startScenario);

        assertEquals(1, session.closed);
    }

    @Test
    void sessionIsClosedWhenTheAdapterFails() {
        CountingSession session = new CountingSession(null);
        Adapter adapter = () -> {
            throw new IllegalStateException("no elements");
        };
        ScenarioActionPerform perform = new ScenarioActionPerform(session, adapter, scenario("st"), context());

        IllegalStateException e = assertThrows(IllegalStateException.class, perform::startScenario);

        assertEquals("no elements", e.getMessage());
        assertEquals(1, session.closed);
    }

    @Test
    void failingCloseDoesNotHideTheScenarioOutcome() {
        CountingSession session = new CountingSession(new IllegalStateException("close failed"));
        ScenarioActionPerform perform = new ScenarioActionPerform(session, Map::of, scenario(), context());

        assertDoesNotThrow(perform::startScenario);

        assertEquals(1, session.closed);
        assertNotNull(perform.getScenarioResult().getStepResultsList());
    }

    @Test
    void failingCloseDoesNotReplaceTheScenarioException() {
        CountingSession session = new CountingSession(new IllegalStateException("close failed"));
        Adapter adapter = () -> Map.of("st", List.of());
        ScenarioActionPerform perform = new ScenarioActionPerform(session, adapter, scenario("st"), context());

        assertThrows(StepActionException.class, perform::startScenario);

        assertEquals(1, session.closed);
    }

}
