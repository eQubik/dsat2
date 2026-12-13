package com.equbik.dsat.api;

import java.util.Map;

/**
 * A live connection to the system under test (browser, HTTP client, ...), opened per scenario.
 **/
public interface ExecutorSession extends AutoCloseable {

    String type();

    /**
     * Reserved: title/url and similar data for results. The engine does not call it yet, so what it returns
     * does not reach a report.
     **/
    default Map<String, String> snapshot() {
        return Map.of();
    }

    @Override
    void close();

}
