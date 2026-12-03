package com.equbik.framework.perform;

import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.actions.ActionRegistry;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.output_models.ActionResult;
import com.equbik.framework.models.output_models.StepResult;
import com.equbik.framework.perform.exceptions.StepActionException;
import com.equbik.framework.services.dictionaries.Status;

import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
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
    private final StepResult stepResult = new StepResult();

    public StepActionPerform(ExecutorSession execution, List<Element> elements, Map<String, String> variables,
                             String stepName, ScenarioContext scenario) {
        this(execution, elements, variables, stepName, scenario, ActionRegistry.builtIn());
    }

    public StepActionPerform(ExecutorSession execution, List<Element> elements, Map<String, String> variables,
                             String stepName, ScenarioContext scenario, ActionRegistry registry) {
        this.execution = execution;
        this.elements = elements;
        this.variables = variables;
        this.stepName = stepName;
        this.scenario = scenario;
        this.registry = registry;
        logger.info(stepName + " step is being performed " + this);
    }

    public void process(Status previousStepResult) {
        stepResult.setStepName(stepName);
        LinkedList<ActionResult> actionsResults = new LinkedList<>();
        getStepResults(actionsResults, previousStepResult, execution);
        stepResult.setActionResultsList(actionsResults);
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
                ElementActionPerform elementAction = new ElementActionPerform(execution, elements.get(0), variables, previousStepResult, scenario, registry);
                results.add(elementAction.getAction());
            } catch (IndexOutOfBoundsException e) {
                logger.warning("There is no available elements provided. Execution is being Skipped.");
                throw new StepActionException("There is no available elements provided");
            }
        }
        for (int i = 1; i < elements.size(); i++) {
            ElementActionPerform elementAction = new ElementActionPerform(execution, elements.get(i), variables, results.get(results.size() - 1).getStatus(), scenario, registry);
            results.add(elementAction.getAction());
        }
    }

    @Override
    public String toString() {
        return "StepActionPerform{" +
                "stepName='" + stepName + '\'' +
                ", elements=" + elements +
                ", variables=" + variables +
                '}';
    }

}
