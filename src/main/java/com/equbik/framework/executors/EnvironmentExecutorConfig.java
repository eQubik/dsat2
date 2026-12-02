package com.equbik.framework.executors;

import com.equbik.dsat.api.ExecutorConfig;
import com.equbik.framework.executors.exceptions.ExecutorException;
import com.equbik.framework.models.input_models.Environment;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class EnvironmentExecutorConfig implements ExecutorConfig {

    /*
     * EnvironmentExecutorConfig class gives an executor plug-in the raw environment entry it was selected by
     */

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final String name;
    private final Environment.Executor entry;

    public EnvironmentExecutorConfig(String name, Environment.Executor entry) {
        this.name = name;
        this.entry = entry;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String type() {
        return entry.getType();
    }

    @Override
    public <T> T as(Class<T> configClass) {
        try {
            return MAPPER.treeToValue(entry.getRaw(), configClass);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new ExecutorException("Executor '" + name + "' config is not valid: " + e.getMessage());
        }
    }

}
