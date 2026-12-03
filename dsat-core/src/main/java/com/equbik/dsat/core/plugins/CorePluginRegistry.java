package com.equbik.dsat.core.plugins;

import com.equbik.dsat.api.ActionProvider;
import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.ElementSourcePlugin;
import com.equbik.dsat.api.ExecutorPlugin;
import com.equbik.dsat.api.PluginRegistry;
import com.equbik.dsat.api.ReporterPlugin;
import com.equbik.dsat.api.ScenarioSourcePlugin;
import com.equbik.dsat.core.actions.ActionRegistry;
import com.equbik.dsat.core.adapters.ElementSourceRegistry;
import com.equbik.dsat.core.executors.ExecutorRegistry;
import com.equbik.dsat.core.input.ScenarioSourceRegistry;
import com.equbik.dsat.core.reports.ReporterRegistry;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class CorePluginRegistry implements PluginRegistry {

    /*
     * CorePluginRegistry class hands what a plug-in contributes to the registry of its kind. A plug-in that is
     * found twice (discovered and added by hand) is registered once; another plug-in with the same id is an error
     */

    private final ExecutorRegistry executors;
    private final ElementSourceRegistry elementSources;
    private final ScenarioSourceRegistry scenarioSources;
    private final ReporterRegistry reporters;
    private final ActionRegistry actions;
    private final Map<String, Class<?>> registered = new LinkedHashMap<>();

    public CorePluginRegistry(ExecutorRegistry executors, ElementSourceRegistry elementSources,
                              ScenarioSourceRegistry scenarioSources, ReporterRegistry reporters,
                              ActionRegistry actions) {
        this.executors = executors;
        this.elementSources = elementSources;
        this.scenarioSources = scenarioSources;
        this.reporters = reporters;
        this.actions = actions;
    }

    public void add(DsatPlugin plugin) {
        Class<?> existing = registered.putIfAbsent(plugin.id(), plugin.getClass());
        if (existing == null) {
            plugin.register(this);
        } else if (existing != plugin.getClass()) {
            throw new IllegalStateException("Plug-in id '" + plugin.id() + "' is used by two plug-ins: "
                    + existing.getName() + " and " + plugin.getClass().getName());
        }
    }

    @Override
    public void executor(ExecutorPlugin executor) {
        executors.register(executor);
    }

    @Override
    public void elementSource(ElementSourcePlugin source) {
        elementSources.register(source);
    }

    @Override
    public void scenarioSource(ScenarioSourcePlugin source) {
        scenarioSources.register(source);
    }

    @Override
    public void reporter(ReporterPlugin reporter) {
        reporters.register(reporter);
    }

    @Override
    public void actions(ActionProvider provider) {
        actions.register(provider);
    }

}
