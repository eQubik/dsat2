package com.equbik.framework.executors;

import com.equbik.dsat.api.ExecutorConfig;
import com.equbik.dsat.api.ExecutorPlugin;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.environments.RestAssuredConfig;
import com.equbik.framework.executions.RestAssuredSetup;
import com.equbik.framework.executors.exceptions.ExecutorException;

import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class RestAssured implements ExecutorPlugin {

    /*
     * RestAssured class is the executor plug-in of the "restassured" type. It binds the raw environment entry,
     * checks it and sets RestAssured up
     */

    private static final Logger logger = Logger.getLogger(RestAssured.class.getName());

    @Override
    public String type() {
        return "restassured";
    }

    @Override
    public ExecutorSession open(ExecutorConfig config, ScenarioContext context) {
        RestAssuredConfig settings = config.as(RestAssuredConfig.class);
        if (settings.getBaseUrl() == null) {
            logger.warning("Base url can't be a null value. Execution is being skipped.");
            throw new ExecutorException("Base url can't be a null value");
        }
        return new RestAssuredSetup(settings.getBaseUrl(), settings.getSocketTimeout(), settings.getConnectionTimeout());
    }

}
