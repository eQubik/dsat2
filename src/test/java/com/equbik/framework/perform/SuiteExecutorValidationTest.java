package com.equbik.framework.perform;

import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.models.input_models.Step;
import com.equbik.framework.perform.exceptions.ScenarioActionException;
import com.equbik.framework.services.JSONParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A scenario names its executor by the key of the environment file; the old "remote" selector is rejected.
 **/
class SuiteExecutorValidationTest {

    private final Environment environment = JSONParser.parseEnvironment(
            "{\"executor\": {\"chrome\": {\"type\": \"selenium\"}, \"api\": {\"type\": \"restassured\"}}}");

    private static Scenario scenario(String executorName, Boolean remote) {
        return new Scenario("d", "scn", new Scenario.Executor(executorName, remote),
                List.of(new Step("st", List.of(), Map.of())));
    }

    @Test
    void definedKeyIsAccepted() {
        assertDoesNotThrow(() -> SuiteActionPerform.validateExecutor(scenario("chrome", null), environment));
    }

    @Test
    void unknownKeyIsRejectedWithTheDefinedKeys() {
        ScenarioActionException e = assertThrows(ScenarioActionException.class,
                () -> SuiteActionPerform.validateExecutor(scenario("selenium", null), environment));

        assertTrue(e.getMessage().contains("'selenium'"), e.getMessage());
        assertTrue(e.getMessage().contains("[api, chrome]"), e.getMessage());
    }

    @Test
    void remoteFlagIsRejected() {
        ScenarioActionException e = assertThrows(ScenarioActionException.class,
                () -> SuiteActionPerform.validateExecutor(scenario("chrome", false), environment));

        assertTrue(e.getMessage().contains("executor.remote"), e.getMessage());
    }

    @Test
    void scenarioJsonWithRemoteKeepsTheFlagForTheCheck() {
        Scenario parsed = JSONParser.parseScenario(
                "{\"name\":\"n\",\"executor\":{\"name\":\"chrome\",\"remote\":true},\"steps\":[{\"step_name\":\"s\"}]}");

        assertEquals(Boolean.TRUE, parsed.getExecutor().getRemote());
        assertThrows(ScenarioActionException.class, () -> SuiteActionPerform.validateExecutor(parsed, environment));
    }

}
