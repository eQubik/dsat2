package com.equbik.dsat.core.reports;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.ReporterPlugin;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.core.context.SecretMasker;
import com.equbik.dsat.core.models.input_models.Environment;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ReporterRegistry {

    /*
     * ReporterRegistry class creates the listeners of the reports section of the environment, each with the
     * plug-in of its type. It knows no report type itself. Without the section the built-in JSON report is
     * written; an empty section switches the reports off. The type is unique among the plug-ins
     */

    private final Map<String, ReporterPlugin> byType = new TreeMap<>();

    // JSON belongs to core (decision 8.1)
    public static ReporterRegistry builtIn() {
        ReporterRegistry registry = new ReporterRegistry();
        registry.register(new JsonReporterPlugin());
        return registry;
    }

    public synchronized void register(ReporterPlugin plugin) {
        String key = plugin.type().toLowerCase(Locale.ROOT);
        ReporterPlugin existing = byType.putIfAbsent(key, plugin);
        if (existing != null) {
            throw new IllegalStateException("Reporter type '" + plugin.type() + "' is registered twice: "
                    + existing.getClass().getName() + " and " + plugin.getClass().getName());
        }
    }

    public List<RunListener> create(Environment environment) {
        return create(environment, System::getenv);
    }

    public List<RunListener> create(Environment environment, Function<String, String> variables) {
        return create(environment, variables, new SecretMasker());
    }

    // The masker is the one of the run: the reports hide the values it learns while the run goes
    public List<RunListener> create(Environment environment, Function<String, String> variables,
                                    SecretMasker masker) {
        List<Environment.Report> entries = environment.getReports() == null
                ? List.of(new Environment.Report(new ObjectMapper().createObjectNode().put("type", "json")))
                : environment.getReports();
        List<RunListener> listeners = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            Environment.Report entry = entries.get(i);
            String where = "Report " + (i + 1) + " of the environment";
            if (entry == null || entry.getType() == null) {
                throw new DsatException(where + " has no type");
            }
            ReporterPlugin plugin = byType.get(entry.getType().toLowerCase(Locale.ROOT));
            if (plugin == null) {
                throw new DsatException(where + " has type '" + entry.getType()
                        + "' with no plug-in. Known types: " + byType.keySet());
            }
            EnvironmentReportConfig config = new EnvironmentReportConfig(entry, variables);
            RunListener listener = plugin.create(config);
            listeners.add(config.masking() ? new MaskingRunListener(listener, masker) : listener);
        }
        return listeners;
    }

}
