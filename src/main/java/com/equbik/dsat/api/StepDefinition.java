package com.equbik.dsat.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A step as the input describes it. Its variables are applied on top of the scenario's.
 **/
public record StepDefinition(String name, List<StepItem> items, Map<String, String> variables) {

    public StepDefinition {
        items = items == null ? List.of() : List.copyOf(items);
        variables = variables == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(variables));
    }

}
