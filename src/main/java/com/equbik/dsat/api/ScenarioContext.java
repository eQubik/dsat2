package com.equbik.dsat.api;

import java.util.Optional;

/**
 * State shared between the steps and elements of one scenario (replaces ids / sharedData / tabs).
 **/
public interface ScenarioContext {

    void put(String key, Object value);

    <T> Optional<T> get(String key, Class<T> type);

    SuiteContext suite();

}
