package com.equbik.dsat.core.perform;

import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.results.StepResult;
import com.equbik.dsat.api.results.Timing;
import com.equbik.dsat.core.actions.ActionRegistry;
import com.equbik.dsat.core.perform.exceptions.StepActionException;

import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class StepActionPerform {

    /*
     * StepActionPerform class performs the elements of a step in order and stores the step's results.
     * Placeholders are substituted per element by ElementActionPerform
     */

    private static final Logger logger = Logger.getLogger(StepActionPerform.class.getName());
    private final ExecutorSession execution;
    private final String stepName;
    private final List<Element> elements;
    private final Map<String, String> variables;
    private final ScenarioContext scenario;
    private final ActionRegistry registry;
    private final RunListener listener;
    private final StepResult stepResult = new StepResult();

    public StepActionPerform(ExecutorSession execution, List<Element> elements, Map<String, String> variables,
                             String stepName, ScenarioContext scenario) {
        this(execution, elements, variables, stepName, scenario, new ActionRegistry());
    }

    public StepActionPerform(ExecutorSession execution, List<Element> elements, Map<String, String> variables,
                             String stepName, ScenarioContext scenario, ActionRegistry registry) {
        this(execution, elements, variables, stepName, scenario, registry, RunListener.none());
    }

    public StepActionPerform(ExecutorSession execution, List<Element> elements, Map<String, String> variables,
                             String stepName, ScenarioContext scenario, ActionRegistry registry,
                             RunListener listener) {
        this.execution = execution;
        this.elements = elements;
        this.variables = variables;
        this.stepName = stepName;
        this.scenario = scenario;
        this.registry = registry;
        this.listener = listener;
        logger.info(stepName + " step is being performed " + this);
    }

    public void process(Status previousStepResult) {
        stepResult.setStepName(stepName);
        stepResult.setStartTime(Timing.now());
        // Set before the first element runs, so the results so far survive an exception
        LinkedList<ActionResult> actionsResults = new LinkedList<>();
        stepResult.setActionResultsList(actionsResults);
        try {
            getStepResults(actionsResults, previousStepResult, execution);
        } catch (RuntimeException e) {
            // The exception ends the scenario: it is shown as a Failed action, the rest of the step as Skipped
            int failedAt = actionsResults.size();
            ScenarioFailure.addFailure(stepResult, e, failedAt < elements.size() ? elements.get(failedAt) : null);
            skipElements(actionsResults, failedAt + 1);
            throw e;
        } finally {
            stepResult.setEndTime(Timing.now());
        }
    }

    /**
     * Reports every element of the step as Skipped, for a step that follows a scenario-ending failure.
     **/
    public void skip() {
        stepResult.setStepName(stepName);
        stepResult.setStartTime(Timing.now());
        LinkedList<ActionResult> actionsResults = new LinkedList<>();
        stepResult.setActionResultsList(actionsResults);
        try {
            skipElements(actionsResults, 0);
        } finally {
            stepResult.setEndTime(Timing.now());
        }
    }

    private void skipElements(LinkedList<ActionResult> results, int from) {
        for (int i = from; i < elements.size(); i++) {
            results.add(new ElementActionPerform(execution, elements.get(i), variables, Status.Failed, scenario,
                    registry, listener).getAction());
        }
    }

    public String getStepName() {
        return stepName;
    }

    public StepResult getStepResult() {
        return stepResult;
    }

    private void getStepResults(LinkedList<ActionResult> results, Status previousStepResult, ExecutorSession execution) {
        logger.info("Previous step result is: " + previousStepResult);
        if(results.isEmpty()) {
            try {
                ElementActionPerform elementAction = new ElementActionPerform(execution, elements.get(0), variables, previousStepResult, scenario, registry, listener);
                results.add(elementAction.getAction());
            } catch (IndexOutOfBoundsException e) {
                logger.warning("There is no available elements provided. Execution is being Skipped.");
                throw new StepActionException("There is no available elements provided");
            }
        }
        for (int i = 1; i < elements.size(); i++) {
            ElementActionPerform elementAction = new ElementActionPerform(execution, elements.get(i), variables, results.get(results.size() - 1).getStatus(), scenario, registry, listener);
            results.add(elementAction.getAction());
        }
    }

    @Override
    public String toString() {
        return "StepActionPerform{" +
                "stepName='" + stepName + '\'' +
                ", elements=" + elements +
                ", variables=" + variables.keySet() +
                '}';
    }

}
