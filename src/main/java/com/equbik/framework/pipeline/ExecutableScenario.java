package com.equbik.framework.pipeline;

import com.equbik.dsat.api.ScenarioDefinition;

import java.util.List;

/**
 * A scenario that is resolved and validated, ready to run: the executor is chosen, the elements are bound.
 * {@code executorName} is the key in the environment file, {@code executorType} is what actions are looked up by.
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
