package com.equbik.dsat.core.perform;

import com.equbik.dsat.api.ExecutorRef;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.testing.StubExecution;
import com.equbik.dsat.core.context.DefaultScenarioContext;
import com.equbik.dsat.core.context.DefaultSuiteContext;
import com.equbik.dsat.core.perform.exceptions.StepActionException;
import com.equbik.dsat.core.pipeline.ExecutableScenario;
import com.equbik.dsat.core.pipeline.ExecutableStep;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The values of the step variables may be credentials: the logs name the variables, never show their values (B14).
 **/
class VariablesLoggingTest {

    private static final String SECRET = "p1n-s3cret";
    private final List<String> messages = new ArrayList<>();
    private final Handler handler = new Handler() {
        @Override
        public void publish(LogRecord record) {
            messages.add(record.getMessage());
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    };
    private final List<Logger> loggers = List.of(Logger.getLogger(ScenarioActionPerform.class.getName()),
            Logger.getLogger(StepActionPerform.class.getName()));

    @BeforeEach
    void capture() {
        loggers.forEach(logger -> {
            logger.setLevel(Level.ALL);
            logger.addHandler(handler);
        });
    }

    @AfterEach
    void release() {
        loggers.forEach(logger -> logger.removeHandler(handler));
    }

    @Test
    void theStepVariablesAreLoggedByNameOnly() {
        ScenarioContext context = new DefaultScenarioContext(new DefaultSuiteContext());
        ScenarioDefinition definition = new ScenarioDefinition("scn", "d", new ExecutorRef("stub"), null, null, null,
                null, null, null);
        ExecutableScenario scenario = new ExecutableScenario(definition, "stub", "stub",
                List.of(new ExecutableStep("st", List.of(), Map.of("$PIN", SECRET))));

        // The step has no elements, so it fails after the constructors have logged
        assertThrows(StepActionException.class,
                () -> new ScenarioActionPerform(new StubExecution("stub"), scenario, context).startScenario());

        String log = String.join("\n", messages);
        assertTrue(log.contains("$PIN"), log);
        assertFalse(log.contains(SECRET), log);
    }

}
