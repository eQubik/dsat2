package com.equbik.dsat;

import com.equbik.framework.models.output_models.ActionResult;
import com.equbik.framework.models.output_models.ScenarioResult;
import com.equbik.framework.models.output_models.StepResult;
import com.equbik.framework.models.output_models.SuiteResult;
import com.equbik.framework.services.dictionaries.Status;

import java.util.List;

/**
 * What {@link Dsat#run()} returns. Running never exits the JVM; the caller decides what to do with the result.
 * Reports and the roll-up of statuses come with the reporters (step 7).
 **/
public final class RunResult {

    private final SuiteResult suite;

    public RunResult(SuiteResult suite) {
        this.suite = suite;
    }

    public SuiteResult suite() {
        return suite;
    }

    public List<ScenarioResult> scenarioResults() {
        return suite.getScenarioResultsList() == null ? List.of() : List.copyOf(suite.getScenarioResultsList());
    }

    /**
     * {@link Status#Failed} when any action failed, {@link Status#Success} otherwise.
     **/
    public Status status() {
        for (ScenarioResult scenario : scenarioResults()) {
            if (scenario.getStepResultsList() == null) {
                continue;
            }
            for (StepResult step : scenario.getStepResultsList()) {
                if (step.getActionResultsList() == null) {
                    continue;
                }
                for (ActionResult action : step.getActionResultsList()) {
                    if (action.getStatus() == Status.Failed) {
                        return Status.Failed;
                    }
                }
            }
        }
        return Status.Success;
    }

    /**
     * 0 when the run passed, 1 when any action failed.
     **/
    public int exitCode() {
        return status() == Status.Failed ? 1 : 0;
    }

}
