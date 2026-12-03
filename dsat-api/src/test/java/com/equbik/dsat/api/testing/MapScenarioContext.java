package com.equbik.dsat.api.testing;

import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.SuiteContext;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory {@link ScenarioContext} (with its own {@link SuiteContext}) for testing actions without core.
 **/
public class MapScenarioContext implements ScenarioContext {

    private final Map<String, Object> data = new HashMap<>();
    private final SuiteContext suite = new MapSuiteContext();

    @Override
    public void put(String key, Object value) {
        put(data, key, value);
    }

    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        return get(data, key, type);
    }

    @Override
    public SuiteContext suite() {
        return suite;
    }

    private static void put(Map<String, Object> data, String key, Object value) {
        if (value == null) {
            data.remove(key);
        } else {
            data.put(key, value);
        }
    }

    private static <T> Optional<T> get(Map<String, Object> data, String key, Class<T> type) {
        Object value = data.get(key);
        if (value == null) {
            return Optional.empty();
        }
        if (!type.isInstance(value)) {
            throw new IllegalStateException("'" + key + "' holds a " + value.getClass().getName()
                    + ", not a " + type.getName());
        }
        return Optional.of(type.cast(value));
    }

    private static final class MapSuiteContext implements SuiteContext {

        private final Map<String, Object> data = new HashMap<>();

        @Override
        public void put(String key, Object value) {
            MapScenarioContext.put(data, key, value);
        }

        @Override
        public <T> Optional<T> get(String key, Class<T> type) {
            return MapScenarioContext.get(data, key, type);
        }

    }

}
