package com.equbik.dsat.core.perform;

import com.equbik.dsat.api.ExecutorRef;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.testing.StubExecution;
import com.equbik.dsat.core.context.DefaultScenarioContext;
import com.equbik.dsat.core.context.DefaultSuiteContext;
import com.equbik.dsat.core.perform.exceptions.ElementActionException;
import com.equbik.dsat.core.perform.exceptions.StepActionException;
import com.equbik.dsat.core.pipeline.ExecutableScenario;
import com.equbik.dsat.core.pipeline.ExecutableStep;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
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

    private static ExecutableScenario scenario(ExecutableStep... steps) {
        ScenarioDefinition definition = new ScenarioDefinition("scn", "d", new ExecutorRef("stub"), null, null, null,
                null, null, null);
        return new ExecutableScenario(definition, "stub", "stub", Arrays.asList(steps));
    }

    private static ExecutableStep emptyStep() {
        return new ExecutableStep("st", List.of(), Map.of());
    }

    private static ExecutableStep stepWithUnknownAction() {
        Element element = new Element(1, "scn", "st", "e", "", "NoSuchAction", "", "", null);
        return new ExecutableStep("st", List.of(element), Map.of());
    }

    @Test
    void sessionIsClosedOnceAfterASuccessfulScenario() {
        CountingSession session = new CountingSession(null);
        ScenarioActionPerform perform = new ScenarioActionPerform(session, scenario(), context());

        perform.startScenario();

        assertEquals(1, session.closed);
        assertEquals("scn", perform.getScenarioResult().getScenarioName());
    }

    @Test
    void sessionIsClosedWhenAStepFailsAndTheExceptionStillPropagates() {
        CountingSession session = new CountingSession(null);
        ScenarioActionPerform perform = new ScenarioActionPerform(session, scenario(emptyStep()), context());

        assertThrows(StepActionException.class, perform::startScenario);

        assertEquals(1, session.closed);
    }

    @Test
    void sessionIsClosedWhenAnActionCanNotBeResolved() {
        CountingSession session = new CountingSession(null);
        ScenarioActionPerform perform = new ScenarioActionPerform(session, scenario(stepWithUnknownAction()), context());

        assertThrows(ElementActionException.class, perform::startScenario);

        assertEquals(1, session.closed);
    }

    @Test
    void failingCloseDoesNotHideTheScenarioOutcome() {
        CountingSession session = new CountingSession(new IllegalStateException("close failed"));
        ScenarioActionPerform perform = new ScenarioActionPerform(session, scenario(), context());

        assertDoesNotThrow(perform::startScenario);

        assertEquals(1, session.closed);
        assertNotNull(perform.getScenarioResult().getStepResultsList());
    }

    @Test
    void failingCloseDoesNotReplaceTheScenarioException() {
        CountingSession session = new CountingSession(new IllegalStateException("close failed"));
        ScenarioActionPerform perform = new ScenarioActionPerform(session, scenario(emptyStep()), context());

        assertThrows(StepActionException.class, perform::startScenario);

        assertEquals(1, session.closed);
    }

}
