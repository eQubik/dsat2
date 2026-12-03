package com.equbik.dsat.api;

/**
 * The raw "adapter" section of the environment file, as it is written.
 **/
public interface SourceConfig {

    /**
     * Value of the "adapter" key, e.g. "csv" or "db".
     **/
    String type();

    /**
     * The plug-in binds the raw JSON to its own class.
     **/
    <T> T as(Class<T> configClass);

}
