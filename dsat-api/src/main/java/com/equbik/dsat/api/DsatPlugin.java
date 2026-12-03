package com.equbik.dsat.api;

/**
 * A bundle that can contribute several things (an executor and its actions, ...).
 **/
public interface DsatPlugin {

    /**
     * "selenium"
     **/
    String id();

    void register(PluginRegistry registry);

}
