package com.equbik.dsat.api;

import java.util.Optional;

/**
 * Explicit cross-scenario sharing inside one suite run.
 **/
public interface SuiteContext {

    void put(String key, Object value);

    <T> Optional<T> get(String key, Class<T> type);

}
