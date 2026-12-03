package com.equbik.dsat.api;

/**
 * What a {@link DsatPlugin} can contribute. Scenario sources and reporters are added with their own SPIs
 * (steps 6-7).
 **/
public interface PluginRegistry {

    void executor(ExecutorPlugin executor);

    void elementSource(ElementSourcePlugin source);

    /**
     * Bundles with many actions.
     **/
    void actions(ActionProvider provider);

}
