package com.equbik.framework.adapters;

import com.equbik.dsat.api.ElementSource;
import com.equbik.dsat.api.ElementSourcePlugin;
import com.equbik.framework.adapters.csv.CsvElementSourcePlugin;
import com.equbik.framework.adapters.exceptions.AdapterConfigException;
import com.equbik.framework.adapters.sql.SqliteElementSourcePlugin;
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

public final class ElementSourceRegistry {

    /*
     * ElementSourceRegistry class opens the element source named by the adapter section of the environment
     * with the plug-in of that type. It knows no source type itself. The type is unique among the plug-ins
     */

    private static final Logger logger = Logger.getLogger(ElementSourceRegistry.class.getName());
    private final Map<String, ElementSourcePlugin> byType = new TreeMap<>();

    // CSV belongs to core (decision 8.1); SQLite is listed here only until it becomes a plug-in module (step 8)
    public static ElementSourceRegistry builtIn() {
        ElementSourceRegistry registry = new ElementSourceRegistry();
        registry.register(new CsvElementSourcePlugin());
        registry.register(new SqliteElementSourcePlugin());
        return registry;
    }

    public synchronized void register(ElementSourcePlugin plugin) {
        String key = plugin.type().toLowerCase(Locale.ROOT);
        ElementSourcePlugin existing = byType.putIfAbsent(key, plugin);
        if (existing != null) {
            throw new IllegalStateException("Element source type '" + plugin.type() + "' is registered twice: "
                    + existing.getClass().getName() + " and " + plugin.getClass().getName());
        }
    }

    public ElementSource open(Environment environment) {
        Environment.Adapter adapter = environment.getAdapter();
        if (adapter == null) {
            logger.warning("Adapter section is missing. Execution is being skipped.");
            throw new AdapterConfigException("Environment has no 'adapter' section");
        }
        if (adapter.getType() == null) {
            logger.warning("Adapter field value can't be a null value. Execution is being skipped.");
            throw new AdapterConfigException("Adapter field value can't be a null value");
        }
        ElementSourcePlugin plugin = byType.get(adapter.getType().toLowerCase(Locale.ROOT));
        if (plugin == null) {
            logger.warning("Wrong adapter type. Execution is being skipped.");
            throw new AdapterConfigException("Wrong adapter type '" + adapter.getType()
                    + "'. Known types: " + byType.keySet());
        }
        logger.info("Set adapter to " + plugin.type());
        return plugin.open(new EnvironmentSourceConfig(adapter));
    }

}
