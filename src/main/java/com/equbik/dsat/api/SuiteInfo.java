package com.equbik.dsat.api;

import java.util.List;

/**
 * What is known about a run before it starts: its name and the scenarios in the order they will run.
 **/
public record SuiteInfo(String name, List<String> scenarios) {

    public SuiteInfo {
        scenarios = scenarios == null ? List.of() : List.copyOf(scenarios);
    }

}
