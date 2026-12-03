package com.equbik.framework.services;

import com.equbik.framework.models.input_models.Environment;
import com.fasterxml.jackson.databind.ObjectMapper;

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

    public static Environment parseEnvironment(String content) {
        ObjectMapper objectMapper = new ObjectMapper();
        try {
            return objectMapper.readValue(content, Environment.class);
        } catch (Exception e) {
            logger.warning("Environment is set to Null, whole execution will be skipped: " + e.getMessage());
            return null;
        }
    }

}
