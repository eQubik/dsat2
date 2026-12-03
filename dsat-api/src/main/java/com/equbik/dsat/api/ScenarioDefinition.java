package com.equbik.dsat.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A scenario in the canonical form: the only thing core executes, whatever the input format was.
 *
 * <p>{@code elements} are optional scenario-level inline definitions; together with the named inline elements
 * written in steps they form the scenario-local dictionary (decision 8.4). {@code dependsOn} is kept in the model,
 * nothing acts on it yet (decision 8.6).</p>
 **/
public record ScenarioDefinition(
        String name,
        String description,
        ExecutorRef executor,
        List<InlineElement> elements,
        List<StepDefinition> steps,
        Map<String, String> variables,
        List<String> dependsOn,
        Set<String> tags,
        SourceInfo origin) {

    public ScenarioDefinition {
        executor = executor == null ? new ExecutorRef(null) : executor;
        elements = elements == null ? List.of() : List.copyOf(elements);
        steps = steps == null ? List.of() : List.copyOf(steps);
        variables = variables == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(variables));
        dependsOn = dependsOn == null ? List.of() : List.copyOf(dependsOn);
        tags = tags == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(tags));
        origin = origin == null ? SourceInfo.unknown() : origin;
    }

}
