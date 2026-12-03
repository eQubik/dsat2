package com.equbik.framework.perform;

import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.actions.ActionRegistry;
import com.equbik.framework.models.output_models.ScenarioResult;
import com.equbik.framework.models.output_models.StepResult;
import com.equbik.framework.pipeline.ExecutableScenario;
import com.equbik.framework.pipeline.ExecutableStep;
import com.equbik.framework.services.dictionaries.Status;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class ScenarioActionPerform {

    /*
     * ScenarioActionPerform class prepares steps for execution and closes the executor session when the scenario
     * ends, however it ends
     */

    private static final Logger logger = Logger.getLogger(ScenarioActionPerform.class.getName());
    private final ExecutableScenario scenario;
    private final ExecutorSession execution;
    private final ScenarioContext context;
    private final ActionRegistry registry;
    private final RunListener listener;
    private final ScenarioResult scenarioResult = new ScenarioResult();

    public ScenarioActionPerform(ExecutorSession execution, ExecutableScenario scenario, ScenarioContext context) {
        this(execution, scenario, context, ActionRegistry.builtIn());
    }

    public ScenarioActionPerform(ExecutorSession execution, ExecutableScenario scenario, ScenarioContext context,
                                 ActionRegistry registry) {
        this(execution, scenario, context, registry, RunListener.none());
    }

    public ScenarioActionPerform(ExecutorSession execution, ExecutableScenario scenario, ScenarioContext context,
                                 ActionRegistry registry, RunListener listener) {
        this.execution = execution;
        this.scenario = scenario;
        this.context = context;
        this.registry = registry;
        this.listener = listener;
        logger.info("Performing scenario: " + this);
    }

    public ExecutableScenario getScenario() {
        return scenario;
    }

    /**
     * What has been done so far: after an exception the finished steps and actions are still here.
     **/
    public ScenarioResult getScenarioResult() {
        return scenarioResult;
    }

    public void startScenario() {
        try {
            scenarioResult.setScenarioName(scenario.name());
            LinkedList<StepActionPerform> stepsList = new LinkedList<>();
            LinkedList<StepResult> stepsResults = new LinkedList<>();
            scenarioResult.setStepResultsList(stepsResults);
            createStepsMap(scenario, stepsList);
            executeSteps(stepsList, stepsResults);
        } finally {
            closeSession();
        }
    }

    private void createStepsMap(ExecutableScenario scenario, List<StepActionPerform> stepsList) {
        for (ExecutableStep step : scenario.steps()) {
            logger.info("Variables for " + step.name() + " initialized: " + step.variables());
            stepsList.add(new StepActionPerform(
                    execution,
                    step.elements(),
                    new HashMap<>(step.variables()),
                    step.name(),
                    context,
                    registry,
                    listener)
            );
        }
    }

    private Status previousStepResult(LinkedList<StepResult> stepResults) {
        try {
            return stepResults.getLast().getActionResultsList().getLast().getStatus();
        } catch (Exception e) {
            return Status.Null;
        }
    }

    private void executeSteps(List<StepActionPerform> stepsList, LinkedList<StepResult> stepsResults) {
        for (StepActionPerform stepAction : stepsList) {
            Status previous = previousStepResult(stepsResults);
            // Added before it runs, so a step that throws is part of the result
            stepsResults.add(stepAction.getStepResult());
            stepAction.process(previous);
        }
    }

    private void closeSession(){
        // A failing close must not hide the scenario's own outcome or exception
        try {
            execution.close();
        } catch (RuntimeException e) {
            logger.warning("Executor session can't be closed: " + e.getMessage());
        }
    }

    @Override
    public String toString() {
        return "ScenarioActionPerform{" +
                "scenario='" + scenario.name() + '\'' +
                ", execution=" + execution +
                '}';
    }

}
