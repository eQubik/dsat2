package com.equbik.dsat.api;

/**
 * What a {@link DsatPlugin} can contribute.
 **/
public interface PluginRegistry {

    void executor(ExecutorPlugin executor);

    void elementSource(ElementSourcePlugin source);

    void scenarioSource(ScenarioSourcePlugin source);

    void reporter(ReporterPlugin reporter);

    /**
     * Bundles with many actions.
     **/
    void actions(ActionProvider provider);

}
