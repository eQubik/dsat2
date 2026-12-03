package com.equbik.framework.executors;

import com.equbik.dsat.api.ExecutorPlugin;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.executors.exceptions.ExecutorException;
import com.equbik.framework.models.input_models.Environment;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ExecutorRegistry {

    /*
     * ExecutorRegistry class finds the executor of a scenario by its key in the environment file only
     * and opens a session with the plug-in of the entry's type. The type is unique among the plug-ins
     */

    private static final Logger logger = Logger.getLogger(ExecutorRegistry.class.getName());
    private final Map<String, ExecutorPlugin> byType = new TreeMap<>();

    public static ExecutorRegistry builtIn() {
        ExecutorRegistry registry = new ExecutorRegistry();
        registry.register(new Selenium());
        registry.register(new RestAssured());
        return registry;
    }

    public synchronized void register(ExecutorPlugin plugin) {
        String key = plugin.type().toLowerCase(Locale.ROOT);
        ExecutorPlugin existing = byType.putIfAbsent(key, plugin);
        if (existing != null) {
            throw new IllegalStateException("Executor type '" + plugin.type() + "' is registered twice: "
                    + existing.getClass().getName() + " and " + plugin.getClass().getName());
        }
    }

    public ExecutorSession open(Environment environment, String name, ScenarioContext context) {
        Environment.Executor entry = entry(environment, name);
        return plugin(name, entry).open(new EnvironmentExecutorConfig(name, entry), context);
    }

    /**
     * The plug-in that serves the executor entry of the environment, without opening anything.
     **/
    public ExecutorPlugin resolve(Environment environment, String name) {
        return plugin(name, entry(environment, name));
    }

    private Environment.Executor entry(Environment environment, String name) {
        Environment.Executor entry = environment.getExecutor() == null ? null : environment.getExecutor().get(name);
        if (entry == null) {
            String defined = environment.getExecutor() == null ? "[]" : new TreeMap<>(environment.getExecutor()).keySet().toString();
            logger.warning("Executor is not defined in the environment. Execution is being skipped.");
            throw new ExecutorException("Executor '" + name + "' is not defined in the environment. Defined: " + defined);
        }
        return entry;
    }

    private ExecutorPlugin plugin(String name, Environment.Executor entry) {
        if (entry.getType() == null) {
            logger.warning("Executor type is missing. Execution is being skipped.");
            throw new ExecutorException("Executor '" + name + "' has no type");
        }
        ExecutorPlugin plugin = byType.get(entry.getType().toLowerCase(Locale.ROOT));
        if (plugin == null) {
            logger.warning("Executor plug-in not found. Execution is being skipped.");
            throw new ExecutorException("Executor '" + name + "' has type '" + entry.getType()
                    + "' with no plug-in. Known types: " + byType.keySet());
        }
        return plugin;
    }

}
