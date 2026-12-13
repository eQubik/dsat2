package com.equbik.dsat.core.perform;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.results.ScenarioResult;
import com.equbik.dsat.api.results.StepResult;
import com.equbik.dsat.api.results.Timing;
import com.equbik.dsat.core.actions.ActionRegistry;

import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.Map;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ScenarioFailure {

    /*
     * ScenarioFailure class turns an exception that ended a scenario into a Failed action of its result, so the
     * scenario is reported, counts in the roll-up and sets the exit code. The action goes into the step that was
     * running; when no step had started (the executor did not open) into a step named "scenario setup"
     */

    static final String SETUP_STEP = "scenario setup";

    private ScenarioFailure() {
    }

    /**
     * @param partial what the scenario had done before it ended, or null when nothing ran at all
     **/
    public static ScenarioResult record(ScenarioResult partial, String scenarioName, Throwable cause) {
        ScenarioResult result = partial == null ? new ScenarioResult() : partial;
        result.setScenarioName(scenarioName);
        if (result.getStepResultsList() == null) {
            result.setStepResultsList(new LinkedList<>());
        }
        if (result.getStepResultsList().isEmpty()) {
            StepResult setup = new StepResult();
            setup.setStepName(SETUP_STEP);
            setup.setStartTime(Timing.now());
            setup.setEndTime(setup.getStartTime());
            result.getStepResultsList().add(setup);
        }
        addFailure(result.getStepResultsList().getLast(), cause, null);
        return result;
    }

    // Also used by a step for the exception that ends it, so its listeners see the failure in the step result;
    // element is the one that was running, or null when the failure is not an element's
    static void addFailure(StepResult step, Throwable cause, Element element) {
        if (step.getActionResultsList() == null) {
            step.setActionResultsList(new LinkedList<>());
        }
        String message = cause.getMessage() == null ? cause.getClass().getName() : cause.getMessage();
        Map<String, String> content = new LinkedHashMap<>();
        content.put("exception", cause.getClass().getName());
        ActionResult failure = new ActionResult().additional(Status.Failed, message, content);
        if (element != null) {
            failure.forElement(element.getId(), element.getName(), ActionRegistry.plainName(element.getActionType()));
        }
        step.getActionResultsList().add(failure);
    }

}
