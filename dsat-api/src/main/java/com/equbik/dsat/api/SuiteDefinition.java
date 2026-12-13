package com.equbik.dsat.api;

import java.util.List;

/**
 * Reserved: everything one run executes, whatever formats it came from. The engine does not use it yet; a run is
 * built from the scenarios of the loaded inputs.
 **/
public record SuiteDefinition(String name, List<ScenarioDefinition> scenarios) {

    public SuiteDefinition {
        scenarios = scenarios == null ? List.of() : List.copyOf(scenarios);
    }

}
