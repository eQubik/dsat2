package com.equbik.framework.perform;

import com.equbik.dsat.api.ExecutorSession;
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
    private final ScenarioResult scenarioResult = new ScenarioResult();

    public ScenarioActionPerform(ExecutorSession execution, ExecutableScenario scenario, ScenarioContext context) {
        this(execution, scenario, context, ActionRegistry.builtIn());
    }

    public ScenarioActionPerform(ExecutorSession execution, ExecutableScenario scenario, ScenarioContext context,
                                 ActionRegistry registry) {
        this.execution = execution;
        this.scenario = scenario;
        this.context = context;
        this.registry = registry;
        logger.info("Performing scenario: " + this);
    }

    public ExecutableScenario getScenario() {
        return scenario;
    }

    public ScenarioResult getScenarioResult() {
        return scenarioResult;
    }

    public void startScenario() {
        try {
            scenarioResult.setScenarioName(scenario.name());
            LinkedList<StepActionPerform> stepsList = new LinkedList<>();
            LinkedList<StepResult> stepsResults = new LinkedList<>();
            createStepsMap(scenario, stepsList);
            executeSteps(stepsList, stepsResults);
            scenarioResult.setStepResultsList(stepsResults);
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
                    registry)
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
            stepAction.process(previousStepResult(stepsResults));
            stepsResults.add(stepAction.getStepResult());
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
