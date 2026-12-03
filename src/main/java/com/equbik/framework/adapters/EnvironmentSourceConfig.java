package com.equbik.framework.adapters;

import com.equbik.dsat.api.SourceConfig;
import com.equbik.framework.adapters.exceptions.AdapterConfigException;
import com.equbik.framework.models.input_models.Environment;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class EnvironmentSourceConfig implements SourceConfig {

    /*
     * EnvironmentSourceConfig class gives an element source plug-in the raw adapter section of the environment
     */

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final Environment.Adapter adapter;

    public EnvironmentSourceConfig(Environment.Adapter adapter) {
        this.adapter = adapter;
    }

    @Override
    public String type() {
        return adapter.getType();
    }

    @Override
    public <T> T as(Class<T> configClass) {
        try {
            return MAPPER.treeToValue(adapter.getRaw(), configClass);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new AdapterConfigException("Adapter '" + adapter.getType() + "' config is not valid: " + e.getMessage());
        }
    }

}
