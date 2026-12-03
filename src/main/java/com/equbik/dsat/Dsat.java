package com.equbik.dsat;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.SuiteContext;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.framework.actions.ActionRegistry;
import com.equbik.framework.adapters.ElementSourceRegistry;
import com.equbik.framework.adapters.csv.CsvElementSourcePlugin;
import com.equbik.framework.context.DefaultScenarioContext;
import com.equbik.framework.context.DefaultSuiteContext;
import com.equbik.framework.executors.ExecutorRegistry;
import com.equbik.framework.input.ScenarioSourceRegistry;
import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.output_models.ScenarioResult;
import com.equbik.framework.models.output_models.SuiteResult;
import com.equbik.framework.perform.ScenarioActionPerform;
import com.equbik.framework.pipeline.ExecutableScenario;
import com.equbik.framework.pipeline.ScenarioPlanner;
import com.equbik.framework.plugins.CorePluginRegistry;
import com.equbik.framework.services.JSONParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class Dsat {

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
    // Execution status(exit/continue), remove hard exceptions

    //TODO
    // Flag to exit/continue scenario if element action fails

    //TODO
    // Check if Global Thread sleep no longer holds failed execution

    //TODO
    // Comment elements

    //TODO
    // Queue instead of list for parallel execution

    //TODO
    // Post Job to be described in scenario

    private static final Logger logger = Logger.getLogger(Dsat.class.getName());
    private final Environment environment;
    private final ExecutorRegistry executorRegistry;
    private final ActionRegistry actionRegistry;
    private final List<ExecutableScenario> scenarios;

    private Dsat(Environment environment, ExecutorRegistry executorRegistry, ActionRegistry actionRegistry,
                 List<ExecutableScenario> scenarios) {
        this.environment = environment;
        this.executorRegistry = executorRegistry;
        this.actionRegistry = actionRegistry;
        this.scenarios = scenarios;
    }

    public static Builder builder() {
        return new Builder();
    }

    public RunResult run() {
        SuiteResult suiteResult = new SuiteResult();
        suiteResult.setSuiteName(UUID.randomUUID().toString());
        LinkedList<ScenarioResult> scenarioResultsList = new LinkedList<>();
        SuiteContext suiteContext = new DefaultSuiteContext();
        for (ExecutableScenario scenario : scenarios) {
            ScenarioContext context = new DefaultScenarioContext(suiteContext);
            ExecutorSession session = executorRegistry.open(environment, scenario.executorName(), context);
            ScenarioActionPerform scenarioActions = new ScenarioActionPerform(session, scenario, context, actionRegistry);
            logger.fine("Scenario: " + scenario.name() + " is getting started");
            scenarioActions.startScenario();
            scenarioResultsList.add(scenarioActions.getScenarioResult());
        }
        suiteResult.setScenarioResultsList(scenarioResultsList);
        return new RunResult(suiteResult);
    }

    public static final class Builder {

        private boolean discovery = true;
        private ClassLoader classLoader = Dsat.class.getClassLoader();
        private Path env;
        private final List<DsatPlugin> plugins = new ArrayList<>();
        private final List<Consumer<ActionRegistry>> actionRegistrations = new ArrayList<>();
        private final List<Object> inputs = new ArrayList<>();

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

        public Builder plugin(DsatPlugin plugin) {
            plugins.add(plugin);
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
            ExecutorRegistry executors = new ExecutorRegistry();
            ElementSourceRegistry elementSources = new ElementSourceRegistry();
            elementSources.register(new CsvElementSourcePlugin());
            ScenarioSourceRegistry scenarioSources = ScenarioSourceRegistry.builtIn();
            ActionRegistry actions = new ActionRegistry();
            registerPlugins(new CorePluginRegistry(executors, elementSources, scenarioSources, actions), actions);

            Environment environment = loadEnvironment();
            List<ScenarioDefinition> definitions = loadScenarios(scenarioSources);
            List<ExecutableScenario> planned =
                    new ScenarioPlanner(environment, executors, elementSources, actions).plan(definitions);
            return new Dsat(environment, executors, actions, planned);
        }

        private void registerPlugins(CorePluginRegistry registry, ActionRegistry actions) {
            if (discovery) {
                for (DsatPlugin plugin : ServiceLoader.load(DsatPlugin.class, classLoader)) {
                    registry.add(plugin);
                }
                ServiceLoader.load(Action.class, classLoader).stream()
                        .forEach(provider -> actions.register(provider.type()));
            }
            plugins.forEach(registry::add);
            actionRegistrations.forEach(registration -> registration.accept(actions));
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
            Environment environment = JSONParser.parseEnvironment(content);
            if (environment == null) {
                throw new DsatException("Can't parse the environment file '" + env + "'");
            }
            return environment;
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
