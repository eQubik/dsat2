package com.equbik.dsat.core.input;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.InputRef;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.ScenarioSourcePlugin;
import com.equbik.dsat.core.input.json.JsonScenarioSourcePlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ScenarioSourceRegistry {

    /*
     * ScenarioSourceRegistry class picks the scenario source plug-in for an input and loads the scenarios. An
     * explicit prefix ("yaml:suite.yml") wins; otherwise the one plug-in that supports the input is used, and more
     * than one is an error. A directory is every file in it that a plug-in supports, in name order
     */

    private static final Logger logger = Logger.getLogger(ScenarioSourceRegistry.class.getName());
    // At least two characters, so that a drive letter ("C:\scenarios") is never taken for a type
    private static final Pattern PREFIX = Pattern.compile("^([A-Za-z][A-Za-z0-9_-]+):(.+)$");
    private final Map<String, ScenarioSourcePlugin> byType = new TreeMap<>();

    // JSON belongs to core (decision 8.1)
    public static ScenarioSourceRegistry builtIn() {
        ScenarioSourceRegistry registry = new ScenarioSourceRegistry();
        registry.register(new JsonScenarioSourcePlugin());
        return registry;
    }

    public synchronized void register(ScenarioSourcePlugin plugin) {
        String key = plugin.type().toLowerCase(Locale.ROOT);
        ScenarioSourcePlugin existing = byType.putIfAbsent(key, plugin);
        if (existing != null) {
            throw new IllegalStateException("Scenario source type '" + plugin.type() + "' is registered twice: "
                    + existing.getClass().getName() + " and " + plugin.getClass().getName());
        }
    }

    public List<ScenarioDefinition> load(String input) {
        InputRef ref = parse(input);
        if (isDirectory(ref.location())) {
            return loadDirectory(ref);
        }
        return read(select(ref), ref);
    }

    private InputRef parse(String input) {
        Matcher matcher = PREFIX.matcher(input);
        if (!matcher.matches()) {
            return new InputRef(input);
        }
        String type = matcher.group(1);
        if (!byType.containsKey(type.toLowerCase(Locale.ROOT))) {
            throw new DsatException("Scenario input '" + input + "': unknown input type '" + type
                    + "'. Known types: " + byType.keySet());
        }
        return new InputRef(type, matcher.group(2), Map.of());
    }

    private List<ScenarioDefinition> loadDirectory(InputRef directory) {
        List<ScenarioDefinition> scenarios = new ArrayList<>();
        try (Stream<Path> entries = Files.list(Path.of(directory.location()))) {
            List<Path> files = entries.filter(Files::isRegularFile).sorted().toList();
            for (Path file : files) {
                InputRef ref = new InputRef(directory.type(), file.toString(), directory.options());
                ScenarioSourcePlugin plugin = directory.type() != null ? select(ref) : supporting(ref);
                if (plugin == null) {
                    logger.fine("No scenario source supports " + file + ". Skipped");
                    continue;
                }
                scenarios.addAll(read(plugin, ref));
            }
        } catch (IOException e) {
            throw new DsatException("Can't read directory '" + directory.location() + "': " + e.getMessage(), e);
        }
        if (scenarios.isEmpty()) {
            throw new DsatException("No scenarios found in directory '" + directory.location()
                    + "'. Known types: " + byType.keySet());
        }
        return scenarios;
    }

    private ScenarioSourcePlugin select(InputRef ref) {
        if (ref.type() != null) {
            return byType.get(ref.type().toLowerCase(Locale.ROOT));
        }
        ScenarioSourcePlugin plugin = supporting(ref);
        if (plugin == null) {
            throw new DsatException("No scenario source supports '" + ref.location() + "'. Known types: "
                    + byType.keySet() + ". Name the type explicitly, e.g. 'json:" + ref.location() + "'");
        }
        return plugin;
    }

    // The one plug-in that supports the input, or null if none does
    private ScenarioSourcePlugin supporting(InputRef ref) {
        List<ScenarioSourcePlugin> candidates = byType.values().stream().filter(p -> p.supports(ref)).toList();
        if (candidates.size() > 1) {
            throw new DsatException("Scenario input '" + ref.location() + "' is ambiguous, these sources support it: "
                    + candidates.stream().map(ScenarioSourcePlugin::type).toList()
                    + ". Name the type explicitly, e.g. '" + candidates.get(0).type() + ":" + ref.location() + "'");
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private List<ScenarioDefinition> read(ScenarioSourcePlugin plugin, InputRef ref) {
        try {
            return plugin.load(ref);
        } catch (DsatException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new DsatException("Can't load scenario input '" + ref.location() + "' (" + plugin.type() + "): "
                    + e.getMessage(), e);
        }
    }

    private static boolean isDirectory(String location) {
        try {
            return Files.isDirectory(Path.of(location));
        } catch (InvalidPathException e) {
            return false;
        }
    }

}
