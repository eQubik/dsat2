package com.equbik.dsat.core.pipeline;

import com.equbik.dsat.api.ScenarioDefinition;

import java.util.List;

/**
 * A scenario that is resolved and validated, ready to run: the executor is chosen, the elements are bound.
 * {@code executorName} is the key in the environment file, {@code executorType} is what actions are looked up by.
 * The planner checks the actions with {@code executorType}; at run time they are looked up by the type of the
 * opened session instead (the two may differ for a third-party plug-in).
 **/
public record ExecutableScenario(ScenarioDefinition definition, String executorName, String executorType,
                                 List<ExecutableStep> steps) {

    public ExecutableScenario {
        steps = List.copyOf(steps);
    }

    public String name() {
        return definition.name();
    }

}
