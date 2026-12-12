package com.equbik.dsat.core.services;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.core.models.input_models.Environment;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class JSONParser {

    /*
     * JSONParser class. Hope there is no need to describe what it's used for
     */

    //TODO
    // To be refactored

    public static Environment parseEnvironment(String content) {
        ObjectMapper objectMapper = new ObjectMapper();
        try {
            return objectMapper.readValue(content, Environment.class);
        } catch (JsonProcessingException e) {
            throw new DsatException(e.getOriginalMessage(), e);
        } catch (IOException e) {
            throw new DsatException(e.getMessage(), e);
        }
    }

}
