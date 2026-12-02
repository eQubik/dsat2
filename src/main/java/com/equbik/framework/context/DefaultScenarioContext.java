package com.equbik.framework.context;

import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.SuiteContext;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class DefaultScenarioContext implements ScenarioContext {

    /*
     * DefaultScenarioContext class holds what the elements of one scenario produce (created ids, tokens).
     * Every scenario gets its own instance, so unrelated scenarios never see each other's data
     */

    private final Map<String, Object> data = new ConcurrentHashMap<>();
    private final SuiteContext suite;

    public DefaultScenarioContext(SuiteContext suite) {
        this.suite = Objects.requireNonNull(suite, "suite");
    }

    @Override
    public void put(String key, Object value) {
        ContextData.put(data, key, value);
    }

    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        return ContextData.get(data, key, type);
    }

    @Override
    public SuiteContext suite() {
        return suite;
    }

}
