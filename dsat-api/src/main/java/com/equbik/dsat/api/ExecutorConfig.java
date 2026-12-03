package com.equbik.dsat.api;

/**
 * One raw executor entry of the environment file.
 **/
public interface ExecutorConfig {

    /**
     * Key in the environment file, e.g. "selenium" or "chrome-grid".
     **/
    String name();

    String type();

    /**
     * The plug-in binds the raw JSON to its own class.
     **/
    <T> T as(Class<T> configClass);

}
