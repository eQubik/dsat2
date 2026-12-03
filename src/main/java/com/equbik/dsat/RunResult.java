package com.equbik.dsat;

import com.equbik.framework.models.output_models.ScenarioResult;
import com.equbik.framework.models.output_models.SuiteResult;
import com.equbik.framework.services.dictionaries.Status;

import java.util.List;

/**
 * What {@link Dsat#run()} returns. Running never exits the JVM; the caller decides what to do with the result.
 * The reports have been written by then (they are listeners of the run).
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
     * The roll-up of every action: {@link Status#Failed} when any action failed or a scenario threw,
     * else {@link Status#Success} (see {@code StatusRollUp} for the other values).
     **/
    public Status status() {
        return suite.getStatus();
    }

    /**
     * 0 unless the run failed, then 1.
     **/
    public int exitCode() {
        return status() == Status.Failed ? 1 : 0;
    }

}
