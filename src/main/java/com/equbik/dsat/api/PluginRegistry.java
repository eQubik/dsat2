package com.equbik.dsat.api;

/**
 * What a {@link DsatPlugin} can contribute. Element sources, scenario sources and reporters are added with their
 * own SPIs (steps 5-7).
 **/
public interface PluginRegistry {

    void executor(ExecutorPlugin executor);

    /**
     * Bundles with many actions.
     **/
    void actions(ActionProvider provider);

}
