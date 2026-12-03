package com.equbik.dsat.api;

import java.util.Map;

/**
 * A live connection to the system under test (browser, HTTP client, ...), opened per scenario.
 **/
public interface ExecutorSession extends AutoCloseable {

    String type();

    /**
     * Title/url and similar data for results.
     **/
    default Map<String, String> snapshot() {
        return Map.of();
    }

    @Override
    void close();

}
