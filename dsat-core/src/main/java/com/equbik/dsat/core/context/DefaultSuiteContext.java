package com.equbik.dsat.core.context;

import com.equbik.dsat.api.SuiteContext;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class DefaultSuiteContext implements SuiteContext {

    /*
     * DefaultSuiteContext class is the explicit place to share data between the scenarios of one suite run.
     * Nothing writes here on its own
     */

    private final Map<String, Object> data = new ConcurrentHashMap<>();

    @Override
    public void put(String key, Object value) {
        ContextData.put(data, key, value);
    }

    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        return ContextData.get(data, key, type);
    }

}
