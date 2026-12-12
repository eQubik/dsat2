package com.equbik.dsat;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.SuiteContext;
import com.equbik.dsat.api.SuiteInfo;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.core.actions.ActionRegistry;
import com.equbik.dsat.core.adapters.ElementSourceRegistry;
import com.equbik.dsat.core.adapters.csv.CsvElementSourcePlugin;
import com.equbik.dsat.core.context.DefaultScenarioContext;
import com.equbik.dsat.core.context.DefaultSuiteContext;
import com.equbik.dsat.core.context.SecretMasker;
import com.equbik.dsat.core.executors.ExecutorRegistry;
import com.equbik.dsat.core.input.ScenarioSourceRegistry;
import com.equbik.dsat.core.models.input_models.Environment;
import com.equbik.dsat.api.results.ScenarioResult;
import com.equbik.dsat.api.results.SuiteResult;
import com.equbik.dsat.api.results.Timing;
import com.equbik.dsat.core.perform.ScenarioActionPerform;
import com.equbik.dsat.core.perform.ScenarioFailure;
import com.equbik.dsat.core.pipeline.ExecutableScenario;
import com.equbik.dsat.core.pipeline.ScenarioPlanner;
import com.equbik.dsat.core.plugins.CorePluginRegistry;
import com.equbik.dsat.core.plugins.PluginDirectory;
import com.equbik.dsat.core.plugins.PluginListing;
import com.equbik.dsat.core.reports.CompositeRunListener;
import com.equbik.dsat.core.reports.MaskingRunListener;
import com.equbik.dsat.core.reports.ReporterRegistry;
import com.equbik.dsat.core.services.JSONParser;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class Dsat implements AutoCloseable {

    /*
     * Dsat class is the main class of the framework and its one entry point: the command line, tests and embedding
     * all build a run with Dsat.builder(). build() discovers the plug-ins, loads the environment and the scenarios
     * and validates everything, nothing is opened yet; run() executes the scenarios and never exits the JVM.
     */

    //TODO
    // Remote execution

    //TODO
    // Name each scenario inside a single suite(to control the flow)

    //TODO
    // Check if Global Thread sleep no longer holds failed execution

    //TODO
    // Comment elements

    //TODO
    // Post Job to be described in scenario

    private static final Logger logger = Logger.getLogger(Dsat.class.getName());
    private final Environment environment;
    private final ExecutorRegistry executorRegistry;
    private final ActionRegistry actionRegistry;
    private final List<ExecutableScenario> scenarios;
    private final RunListener listener;
    private final PluginDirectory pluginDirectory;
    private final SecretMasker secrets;

    private Dsat(Environment environment, ExecutorRegistry executorRegistry, ActionRegistry actionRegistry,
                 List<ExecutableScenario> scenarios, RunListener listener, PluginDirectory pluginDirectory,
                 SecretMasker secrets) {
        this.environment = environment;
        this.executorRegistry = executorRegistry;
        this.actionRegistry = actionRegistry;
        this.scenarios = scenarios;
        this.listener = listener;
        this.pluginDirectory = pluginDirectory;
        this.secrets = secrets;
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Closes the class loader of the plug-in directory (if there is one), which releases the jar files. run() does
     * not close it, so one build can run more than once; without a plug-in directory there is nothing to close.
     **/
    @Override
    public void close() {
        if (pluginDirectory != null) {
            pluginDirectory.close();
        }
    }

    /**
     * Runs every scenario and reports to the listeners. A scenario that throws is a Failed scenario of the result
     * and the next one runs; the suite is reported even when something worse escapes.
     **/
    public RunResult run() {
        SuiteResult suiteResult = new SuiteResult();
        suiteResult.setSuiteName(UUID.randomUUID().toString());
        LinkedList<ScenarioResult> scenarioResultsList = new LinkedList<>();
        suiteResult.setScenarioResultsList(scenarioResultsList);
        SuiteContext suiteContext = new DefaultSuiteContext();
        suiteContext.put(SecretMasker.KEY, secrets);
        suiteResult.setStartTime(Timing.now());
        listener.suiteStarted(new SuiteInfo(suiteResult.getSuiteName(),
                scenarios.stream().map(ExecutableScenario::name).toList()));
        try {
            for (ExecutableScenario scenario : scenarios) {
                listener.scenarioStarted(scenario.name());
                String startTime = Timing.now();
                ScenarioResult result = runScenario(scenario, suiteContext, startTime, scenarioResultsList);                result.setStartTime(startTime);
                result.setEndTime(Timing.now());
                scenarioResultsList.add(result);
                listener.scenarioFinished(result);
            }
        } finally {
            suiteResult.setEndTime(Timing.now());
            listener.suiteFinished(suiteResult);
        }
        return new RunResult(suiteResult);
    }

    private ScenarioResult runScenario(ExecutableScenario scenario, SuiteContext suiteContext, String startTime,
                                       List<ScenarioResult> results) {
        ScenarioActionPerform scenarioActions = null;
        try {
            ScenarioContext context = new DefaultScenarioContext(suiteContext);
            ExecutorSession session = executorRegistry.open(environment, scenario.executorName(), context);
            scenarioActions = new ScenarioActionPerform(session, scenario, context, actionRegistry, listener);
            logger.fine("Scenario: " + scenario.name() + " is getting started");
            scenarioActions.startScenario();
            return scenarioActions.getScenarioResult();
        } catch (RuntimeException e) {
            logger.warning("Scenario " + scenario.name() + " is aborted: " + e.getMessage());
            if (scenarioActions != null && scenarioActions.hasRecorded(e)) {
                return scenarioActions.getScenarioResult();
            }
            return ScenarioFailure.record(scenarioActions == null ? null : scenarioActions.getScenarioResult(),
                    scenario.name(), e);
        } catch (Error e) {
            // An Error still ends the run, but the report shows the scenario and where it stopped
            logger.warning("Scenario " + scenario.name() + " is aborted by " + e.getClass().getName());
            ScenarioResult partial = ScenarioFailure.record(
                    scenarioActions == null ? null : scenarioActions.getScenarioResult(), scenario.name(), e);
            partial.setStartTime(startTime);
            partial.setEndTime(Timing.now());
            results.add(partial);
            listener.scenarioFinished(partial);
            throw e;
        }
    }

    public static final class Builder {

        private boolean discovery = true;
        private ClassLoader classLoader = Dsat.class.getClassLoader();
        private Path pluginDir;
        private Consumer<String> startupListing;
        private Path env;
        private boolean checkEnvVariables = true;
        private final List<DsatPlugin> plugins = new ArrayList<>();
        private final List<Consumer<ActionRegistry>> actionRegistrations = new ArrayList<>();
        private final List<Object> inputs = new ArrayList<>();
        private final List<ListenerEntry> listeners = new ArrayList<>();

        private record ListenerEntry(RunListener listener, boolean masked) {
        }

        private Builder() {
        }

        /**
         * On by default: plug-ins and actions on the class path are found by ServiceLoader.
         **/
        public Builder discovery(boolean enabled) {
            this.discovery = enabled;
            return this;
        }

        /**
         * The loader handed to ServiceLoader explicitly, not through the thread context.
         **/
        public Builder classLoader(ClassLoader classLoader) {
            this.classLoader = classLoader;
            return this;
        }

        /**
         * The plugins/ folder (decision 9.1): every {@code *.jar} directly in it is a plug-in jar. All of them share
         * one parent-first class loader (the parent is {@link #classLoader(ClassLoader)}), found by ServiceLoader
         * with that loader. A directory that does not exist, a jar that is not a plug-in or was built against an
         * incompatible dsat-api, and a duplicate between two jars fail build(), naming the jar(s). Close the
         * {@code Dsat} to release the jars.
         **/
        public Builder pluginDir(Path directory) {
            this.pluginDir = directory;
            return this;
        }

        /**
         * Where the start-up listing of the loaded plug-ins goes, line by line; by default it is logged at INFO.
         **/
        public Builder startupListing(Consumer<String> sink) {
            this.startupListing = sink;
            return this;
        }

        /**
         * On by default: build() reports every {@code ${env:NAME}} of the elements whose variable is not set, next to
         * the other validation problems. Switch it off when the run happens somewhere else than the build (the
         * variable is then only needed, and checked, when the element runs). A {@code ${ref:}} that is malformed or
         * names an element that does not run earlier in the scenario is always reported.
         **/
        public Builder checkEnvVariables(boolean enabled) {
            this.checkEnvVariables = enabled;
            return this;
        }

        public Builder plugin(DsatPlugin plugin) {
            plugins.add(plugin);
            return this;
        }

        /**
         * Listens to the run next to the reports of the environment, e.g. to assert on events in a test.
         **/
        public Builder listener(RunListener listener) {
            return listener(listener, true);
        }

        /**
         * Like {@link #listener(RunListener)}. A listener is given the results with the secrets of the run (values
         * read from {@code ${env:NAME}}) hidden; {@code masked = false} hands it the raw results.
         **/
        public Builder listener(RunListener listener, boolean masked) {
            listeners.add(new ListenerEntry(listener, masked));
            return this;
        }

        public Builder action(Class<? extends Action> type) {
            actionRegistrations.add(registry -> registry.register(type));
            return this;
        }

        @SafeVarargs
        public final Builder actions(Class<? extends Action>... types) {
            for (Class<? extends Action> type : types) {
                action(type);
            }
            return this;
        }

        /**
         * A lambda has no metadata, so it is registered with an explicit executor type and name.
         **/
        public Builder action(String executor, String name, Action action) {
            return action(executor, name, () -> action, action.getClass().getName());
        }

        public Builder action(String executor, String name, Supplier<? extends Action> factory) {
            return action(executor, name, factory, factory.getClass().getName());
        }

        private Builder action(String executor, String name, Supplier<? extends Action> factory, String origin) {
            actionRegistrations.add(registry -> registry.register(executor, name, factory::get, origin));
            return this;
        }

        public Builder env(String path) {
            return env(path == null ? null : Path.of(path));
        }

        public Builder env(Path path) {
            this.env = path;
            return this;
        }

        /**
         * Files, directories or {@code type:location} inputs, run in the order they are given.
         **/
        public Builder scenarios(String... inputs) {
            this.inputs.addAll(List.of(inputs));
            return this;
        }

        /**
         * A scenario in the canonical model, no files needed.
         **/
        public Builder scenario(ScenarioDefinition scenario) {
            this.inputs.add(scenario);
            return this;
        }

        /**
         * Discovers, loads, resolves and validates. Nothing is opened, so build() alone is a dry run.
         **/
        public Dsat build() {
            PluginDirectory pluginDirectory = pluginDir == null ? null : PluginDirectory.open(pluginDir, classLoader);
            try {
                return build(pluginDirectory);
            } catch (RuntimeException | Error e) {
                if (pluginDirectory != null) {
                    try {
                        pluginDirectory.close();
                    } catch (RuntimeException closing) {
                        e.addSuppressed(closing);
                    }
                }
                throw e;
            }
        }

        private Dsat build(PluginDirectory pluginDirectory) {
            ExecutorRegistry executors = new ExecutorRegistry();
            ElementSourceRegistry elementSources = new ElementSourceRegistry();
            elementSources.register(new CsvElementSourcePlugin());
            ScenarioSourceRegistry scenarioSources = ScenarioSourceRegistry.builtIn();
            ReporterRegistry reporters = ReporterRegistry.builtIn();
            ActionRegistry actions = new ActionRegistry();
            CorePluginRegistry registry =
                    new CorePluginRegistry(executors, elementSources, scenarioSources, reporters, actions);
            registerPlugins(registry, actions, pluginDirectory);
            listPlugins(registry, actions);

            Environment environment = loadEnvironment();
            SecretMasker secrets = new SecretMasker();
            List<RunListener> allListeners = new ArrayList<>(reporters.create(environment, System::getenv, secrets));
            allListeners.addAll(listeners.stream()
                    .map(entry -> entry.masked() ? new MaskingRunListener(entry.listener(), secrets) : entry.listener())
                    .toList());
            List<ScenarioDefinition> definitions = loadScenarios(scenarioSources);
            List<ExecutableScenario> planned =
                    new ScenarioPlanner(environment, executors, elementSources, actions, System::getenv,
                            checkEnvVariables).plan(definitions);
            return new Dsat(environment, executors, actions, planned, new CompositeRunListener(allListeners),
                    pluginDirectory, secrets);
        }

        private void registerPlugins(CorePluginRegistry registry, ActionRegistry actions,
                                     PluginDirectory pluginDirectory) {
            if (discovery || pluginDirectory != null) {
                ClassLoader loader = pluginDirectory == null ? classLoader : pluginDirectory.classLoader();
                // the loader of the folder also sees the services of its parent; discovery(false) keeps only the jars
                Predicate<Class<?>> wanted = type -> discovery || type.getClassLoader() == loader;
                try {
                    ServiceLoader.load(DsatPlugin.class, loader).stream()
                            .filter(provider -> wanted.test(provider.type()))
                            .forEach(provider -> registry.add(provider.get()));
                    ServiceLoader.load(Action.class, loader).stream()
                            .filter(provider -> wanted.test(provider.type()))
                            .forEach(provider -> registerAction(actions, provider.type()));
                } catch (ServiceConfigurationError e) {
                    String source = pluginDirectory == null ? "the class path" : "'" + pluginDirectory.directory() + "'";
                    throw new DsatException("A plug-in of " + source + " can't be loaded: " + e.getMessage(), e);
                }
            }
            plugins.forEach(registry::add);
            actionRegistrations.forEach(registration -> registration.accept(actions));
        }

        private void registerAction(ActionRegistry actions, Class<? extends Action> type) {
            try {
                actions.register(type);
            } catch (IllegalArgumentException e) {
                throw new DsatException("Action " + type.getName() + " can't be registered: " + e.getMessage(), e);
            }
        }

        private void listPlugins(CorePluginRegistry registry, ActionRegistry actions) {
            List<String> lines = PluginListing.lines(registry, actions);
            if (startupListing != null) {
                lines.forEach(startupListing);
            } else {
                logger.info(String.join(System.lineSeparator(), lines));
            }
        }

        private Environment loadEnvironment() {
            if (env == null) {
                throw new DsatException("No environment file given. Use env(...)");
            }
            String content;
            try {
                content = Files.readString(env);
            } catch (IOException e) {
                throw new DsatException("Can't read the environment file '" + env + "': " + e.getMessage(), e);
            }
            Environment environment;
            try {
                environment = JSONParser.parseEnvironment(content);
            } catch (DsatException e) {
                throw new DsatException("Can't parse the environment file '" + env + "': " + e.getMessage(), e);
            }
            if (environment == null) {
                throw new DsatException("Can't parse the environment file '" + env + "': it has no content");
            }
            resolveAdapterPath(environment);
            return environment;
        }

        // A relative adapter_path is taken relative to the environment file when the file is there; else it stays as
        // written (relative to the working directory, as before). A "jdbc:sqlite:" path is left alone
        private void resolveAdapterPath(Environment environment) {
            Environment.Adapter adapter = environment.getAdapter();
            if (adapter == null || !(adapter.getRaw() instanceof ObjectNode node)
                    || node.get("adapter_path") == null || !node.get("adapter_path").isTextual()) {
                return;
            }
            String text = node.get("adapter_path").asText();
            try {
                Path path = Path.of(text);
                Path beside = env.toAbsolutePath().resolveSibling(path);
                if (!path.isAbsolute() && Files.exists(beside)) {
                    node.put("adapter_path", beside.normalize().toString());
                }
            } catch (InvalidPathException e) {
                // not a file path (e.g. a JDBC URL): nothing to resolve
            }
        }

        private List<ScenarioDefinition> loadScenarios(ScenarioSourceRegistry sources) {
            List<ScenarioDefinition> definitions = new ArrayList<>();
            for (Object input : inputs) {
                if (input instanceof ScenarioDefinition definition) {
                    definitions.add(definition);
                } else {
                    definitions.addAll(sources.load((String) input));
                }
            }
            if (definitions.isEmpty()) {
                throw new DsatException("No scenarios given. Use scenarios(...) or scenario(...)");
            }
            return definitions;
        }

    }

}
