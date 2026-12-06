package com.equbik.dsat.api;

import com.equbik.dsat.api.results.ScenarioResult;
import com.equbik.dsat.api.results.StepResult;
import com.equbik.dsat.api.results.SuiteResult;

/**
 * Follows a run as it happens. Reports are listeners (see {@link ReporterPlugin}), so live output, screenshots on
 * failure and external systems need no further SPI. Every method does nothing by default.
 * <p>
 * Core calls the listener from the thread that runs the scenarios and survives a listener that throws: the
 * exception is logged and the run goes on. {@link #suiteFinished} is called even when a scenario threw.
 **/
public interface RunListener {

    /**
     * Before the first scenario.
     **/
    default void suiteStarted(SuiteInfo suite) {
    }

    /**
     * Before the scenario's executor is opened. Always followed by {@link #scenarioFinished}.
     **/
    default void scenarioStarted(String scenarioName) {
    }

    /**
     * Before the first element of the step.
     **/
    default void stepStarted(String scenarioName, String stepName) {
    }

    /**
     * After the step ended, however it ended: with the result of each element, and the Failed action of the
     * exception in it when an element threw (the rest of the scenario does not run then).
     **/
    default void stepFinished(StepResult result) {
    }

    /**
     * After the scenario ended, however it ended. A scenario that threw has a Failed action in its result.
     **/
    default void scenarioFinished(ScenarioResult result) {
    }

    /**
     * After each element: executed, skipped after an earlier failure, or thrown. The element is a copy of the
     * template as it was loaded (placeholders not substituted, so secrets are not handed out).
     **/
    default void actionFinished(ActionResult result, Element element) {
    }

    /**
     * After the last scenario, with the status of the suite rolled up.
     **/
    default void suiteFinished(SuiteResult result) {
    }

    static RunListener none() {
        return new RunListener() {
        };
    }

}
