package com.equbik.dsat.api;

/**
 * One entry of the "reports" section of the environment file, as it is written. Text values may use
 * {@code ${env:NAME}}; it is resolved before the plug-in sees the value.
 **/
public interface ReportConfig {

    /**
     * Value of the "type" key, e.g. "json".
     **/
    String type();

    /**
     * Text of a property, or null when it is not set.
     **/
    String get(String name);

    /**
     * The plug-in binds the raw JSON to its own class.
     **/
    <T> T as(Class<T> configClass);

}
