package com.equbik.dsat.api;

import java.util.List;

/**
 * Reads scenarios of one input format and turns them into the canonical model.
 **/
public interface ScenarioSourcePlugin {

    /**
     * "json", "yaml", "feature", "csv".
     **/
    String type();

    /**
     * Whether this plug-in reads the input, e.g. by file extension. Not asked when the input names its type
     * explicitly.
     **/
    boolean supports(InputRef input);

    /**
     * One input may yield many scenarios.
     **/
    List<ScenarioDefinition> load(InputRef input);

}
