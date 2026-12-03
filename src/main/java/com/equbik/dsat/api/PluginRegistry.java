package com.equbik.dsat.api;

/**
 * What a {@link DsatPlugin} can contribute. Reporters are added with their own SPI (step 7).
 **/
public interface PluginRegistry {

    void executor(ExecutorPlugin executor);

    void elementSource(ElementSourcePlugin source);

    void scenarioSource(ScenarioSourcePlugin source);

    /**
     * Bundles with many actions.
     **/
    void actions(ActionProvider provider);

}
