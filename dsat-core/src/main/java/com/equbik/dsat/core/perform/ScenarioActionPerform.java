package com.equbik.dsat.core.perform;

import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.results.ScenarioResult;
import com.equbik.dsat.api.results.StepResult;
import com.equbik.dsat.core.actions.ActionRegistry;
import com.equbik.dsat.core.pipeline.ExecutableScenario;
import com.equbik.dsat.core.pipeline.ExecutableStep;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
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
    // The exception of a step: its step has already recorded it as a Failed action
    private RuntimeException recorded;

    public ScenarioActionPerform(ExecutorSession execution, ExecutableScenario scenario, ScenarioContext context) {
        this(execution, scenario, context, new ActionRegistry());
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

    /**
     * Whether the exception came out of a step, which has recorded it as a Failed action in its result already.
     **/
    public boolean hasRecorded(RuntimeException exception) {
        return recorded != null && recorded == exception;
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
            listener.stepStarted(scenario.name(), stepAction.getStepName());
            try {
                stepAction.process(previous);
            } catch (RuntimeException e) {
                recorded = e;
                throw e;
            } finally {
                listener.stepFinished(stepAction.getStepResult());
            }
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
