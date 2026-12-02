package com.equbik.framework.context;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

final class ContextData {

    /*
     * ContextData class holds the rules the scenario and the suite context share:
     * a null value removes the key, a value of another type reads as absent
     */

    private ContextData() {
    }

    static void put(Map<String, Object> data, String key, Object value) {
        Objects.requireNonNull(key, "key");
        if (value == null) {
            data.remove(key);
        } else {
            data.put(key, value);
        }
    }

    static <T> Optional<T> get(Map<String, Object> data, String key, Class<T> type) {
        Object value = data.get(key);
        return type.isInstance(value) ? Optional.of(type.cast(value)) : Optional.empty();
    }

}
