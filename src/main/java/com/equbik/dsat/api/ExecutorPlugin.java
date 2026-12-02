package com.equbik.dsat.api;

/**
 * Opens sessions of one executor type.
 **/
public interface ExecutorPlugin {

    /**
     * "selenium", "restassured".
     **/
    String type();

    ExecutorSession open(ExecutorConfig config, ScenarioContext context);

}
