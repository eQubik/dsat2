package com.equbik.dsat.api;

import java.util.List;

/**
 * Everything one run executes, whatever formats it came from.
 **/
public record SuiteDefinition(String name, List<ScenarioDefinition> scenarios) {

    public SuiteDefinition {
        scenarios = scenarios == null ? List.of() : List.copyOf(scenarios);
    }

}
