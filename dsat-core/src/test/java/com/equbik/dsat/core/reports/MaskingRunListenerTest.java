package com.equbik.dsat.core.reports;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.results.ScenarioResult;
import com.equbik.dsat.api.results.StepResult;
import com.equbik.dsat.api.results.SuiteResult;
import com.equbik.dsat.core.context.SecretMasker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class MaskingRunListenerTest {

    private final SecretMasker masker = new SecretMasker();
    private final List<Object> seen = new ArrayList<>();
    private final RunListener recorder = new RunListener() {
        @Override
        public void stepFinished(StepResult result) {
            seen.add(result);
        }

        @Override
        public void scenarioFinished(ScenarioResult result) {
            seen.add(result);
        }

        @Override
        public void suiteFinished(SuiteResult result) {
            seen.add(result);
        }

        @Override
        public void actionFinished(com.equbik.dsat.api.ActionResult result, Element element) {
            seen.add(result);
        }
    };

    private static StepResult step(String text) {
        return new StepResult("st", new LinkedList<>(List.of(new ActionResult().standard(Status.Failed, text))),
                "2026-01-01T00:00:00", "2026-01-01T00:00:01");
    }

    @Test
    void textsOfEveryEventAreMaskedOnCopiesAndTheRunsResultsStayIntact() {
        masker.register("topsecret");
        MaskingRunListener listener = new MaskingRunListener(recorder, masker);
        StepResult step = step("token=topsecret");
        ScenarioResult scenario = new ScenarioResult("sc", new LinkedList<>(List.of(step)), "s", "e");
        SuiteResult suite = new SuiteResult("su", new LinkedList<>(List.of(scenario)), "s", "e");

        listener.actionFinished(com.equbik.dsat.api.ActionResult.of(Status.Failed, "a topsecret",
                Map.of("body", "topsecret!")), new Element());
        listener.stepFinished(step);
        listener.scenarioFinished(scenario);
        listener.suiteFinished(suite);

        com.equbik.dsat.api.ActionResult action = (com.equbik.dsat.api.ActionResult) seen.get(0);
        assertEquals("a ****", action.message());
        assertEquals(Map.of("body", "****!"), action.details());
        StepResult maskedStep = (StepResult) seen.get(1);
        assertEquals("token=****", maskedStep.getActionResultsList().get(0).getExecutionContent().get("actionInfo"));
        assertEquals("2026-01-01T00:00:00", maskedStep.getStartTime());
        assertEquals(Status.Failed, maskedStep.getStatus());
        assertEquals("token=****", ((ScenarioResult) seen.get(2)).getStepResultsList().get(0)
                .getActionResultsList().get(0).getExecutionContent().get("actionInfo"));
        assertEquals("token=****", ((SuiteResult) seen.get(3)).getScenarioResultsList().get(0).getStepResultsList()
                .get(0).getActionResultsList().get(0).getExecutionContent().get("actionInfo"));
        assertNotSame(step, maskedStep);
        assertEquals("token=topsecret", step.getActionResultsList().get(0).getExecutionContent().get("actionInfo"));
    }

    @Test
    void withoutSecretsTheResultsArePassedAsTheyAre() {
        MaskingRunListener listener = new MaskingRunListener(recorder, masker);
        StepResult step = step("nothing to hide");

        listener.stepFinished(step);

        assertSame(step, seen.get(0));
    }

}
