package com.equbik.framework.services;

import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.models.output_models.SuiteResult;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class JSONParser {

    /*
     * JSONParser class. Hope there is no need to describe what it's used for
     */

    //TODO
    // To be refactored

    private static final Logger logger = Logger.getLogger(JSONParser.class.getName());

    public static Scenario parseScenario(String content) {
        ObjectMapper objectMapper = new ObjectMapper();
        try {
            return objectMapper.readValue(content, Scenario.class);
        } catch (Exception e) {
            logger.warning("Scenario is set to Null, its execution will be skipped: " + e.getMessage());
            return null;
        }
    }

    public static Environment parseEnvironment(String content) {
        ObjectMapper objectMapper = new ObjectMapper();
        try {
            return objectMapper.readValue(content, Environment.class);
        } catch (Exception e) {
            logger.warning("Environment is set to Null, whole execution will be skipped: " + e.getMessage());
            return null;
        }
    }

    public static void convertSuite(SuiteResult suiteResult) {
        ObjectMapper objectMapper = new ObjectMapper();
        try {
            File directory = new File("results");
            if (!directory.exists()) {
                boolean isMkdir = directory.mkdirs();
                logger.info("Creating directory: " + isMkdir);
            }
            File file = new File(directory + "/" + suiteResult.getSuiteName() + ".json");
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(file, suiteResult);
        } catch (IOException e) {
            logger.warning("Error creating suite result: " + e.getMessage());
        }
    }

}
