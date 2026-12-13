package com.equbik.dsat.core.pipeline;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.ValidationException;
import com.equbik.dsat.api.ElementRef;
import com.equbik.dsat.api.ElementSource;
import com.equbik.dsat.api.ExecutorPlugin;
import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.StepDefinition;
import com.equbik.dsat.api.StepItem;
import com.equbik.dsat.core.actions.ActionRegistry;
import com.equbik.dsat.core.adapters.ElementIndex;
import com.equbik.dsat.core.adapters.ElementSourceRegistry;
import com.equbik.dsat.core.context.Substitution;
import com.equbik.dsat.core.executors.ExecutorRegistry;
import com.equbik.dsat.api.ExecutorException;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.core.models.input_models.Environment;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ScenarioPlanner {

    /*
     * ScenarioPlanner class turns the canonical scenarios into executable ones: it chooses the executor, binds
     * every element name (the inline dictionary of the scenario first, the element source second) and checks that
     * every action exists. It also checks the explicit placeholders of the elements (${env:}, ${ref:}), see
     * checkPlaceholders. Every problem is collected and reported at once, before anything is opened or run.
     * The element source is opened only when a name has to be looked up in it
     */

    private static final Logger logger = Logger.getLogger(ScenarioPlanner.class.getName());
    private final Environment environment;
    private final ExecutorRegistry executors;
    private final ElementSourceRegistry sources;
    private final ActionRegistry actions;
    private final Function<String, String> variables;
    private final boolean checkEnvVariables;

    public ScenarioPlanner(Environment environment, ExecutorRegistry executors, ElementSourceRegistry sources,
                           ActionRegistry actions) {
        this(environment, executors, sources, actions, System::getenv, true);
    }

    public ScenarioPlanner(Environment environment, ExecutorRegistry executors, ElementSourceRegistry sources,
                           ActionRegistry actions, Function<String, String> variables, boolean checkEnvVariables) {
        this.environment = environment;
        this.executors = executors;
        this.sources = sources;
        this.actions = actions;
        this.variables = variables;
        this.checkEnvVariables = checkEnvVariables;
    }

    public List<ExecutableScenario> plan(List<ScenarioDefinition> scenarios) {
        List<String> problems = new ArrayList<>();
        List<Map<String, Element>> dictionaries = new ArrayList<>();
        boolean needsStorage = false;
        for (ScenarioDefinition scenario : scenarios) {
            Map<String, Element> dictionary = dictionary(scenario, problems);
            dictionaries.add(dictionary);
            needsStorage |= references(scenario).anyMatch(name -> !dictionary.containsKey(name));
        }
        ElementIndex index = needsStorage ? loadElements() : null;
        List<ExecutableScenario> planned = new ArrayList<>();
        for (int i = 0; i < scenarios.size(); i++) {
            ExecutableScenario scenario = plan(scenarios.get(i), dictionaries.get(i), index, problems);
            if (scenario != null) {
                planned.add(scenario);
            }
        }
        if (!problems.isEmpty()) {
            problems.forEach(problem -> logger.warning("Validation: " + problem));
            throw new ValidationException(problems);
        }
        return planned;
    }

    private ElementIndex loadElements() {
        Environment.Adapter adapter = environment.getAdapter();
        String type = adapter == null ? null : adapter.getType();
        try (ElementSource source = sources.open(environment)) {
            return new ElementIndex(source.load());
        } catch (DsatException e) {
            throw e;
        } catch (RuntimeException e) {
            // A plug-in can't throw DsatException, so every set-up failure of the source is wrapped here
            String of = type == null ? "The element source" : "The element source '" + type + "'";
            throw new DsatException(of + " can't be read: " + e.getMessage(), e);
        }
    }

    private ExecutableScenario plan(ScenarioDefinition scenario, Map<String, Element> dictionary, ElementIndex index,
                                    List<String> problems) {
        int before = problems.size();
        String where = where(scenario);
        if (scenario.name() == null || scenario.name().isBlank()) {
            problems.add(where + " has no name");
        }
        String executorName = executorName(scenario, where, problems);
        String executorType = executorType(executorName, where, problems);
        if (scenario.steps().isEmpty()) {
            problems.add(where + " has no steps");
        }
        List<ExecutableStep> steps = new ArrayList<>();
        for (StepDefinition step : scenario.steps()) {
            steps.add(plan(scenario, step, dictionary, index, executorName, executorType, problems));
        }
        checkPlaceholders(scenario, steps, problems);
        return problems.size() == before ? new ExecutableScenario(scenario, executorName, executorType, steps) : null;
    }

    // What the run would abort on at the element, found before anything runs: an environment variable that is not
    // set (unless the check is switched off), a malformed ${ref:}, and a ${ref:} whose element does not run earlier
    // in the scenario. The field of a ${ref:} is not checked: an action decides what it stores
    private void checkPlaceholders(ScenarioDefinition scenario, List<ExecutableStep> steps, List<String> problems) {
        Set<String> earlier = new HashSet<>();
        for (ExecutableStep step : steps) {
            for (Element element : step.elements()) {
                String where = where(scenario) + ", step '" + step.name() + "', element '" + element.getName() + "'";
                for (Substitution.Placeholder placeholder : Substitution.placeholders(element)) {
                    String reason = placeholder.kind().equals("env")
                            ? unsetVariable(placeholder.name()) : unknownReference(placeholder.name(), earlier);
                    if (reason != null) {
                        problems.add(where + ": can't resolve " + placeholder.text() + ": " + reason);
                    }
                }
                if (element.getId() != null) {
                    earlier.add(String.valueOf(element.getId()));
                }
            }
        }
    }

    private String unsetVariable(String name) {
        if (checkEnvVariables && variables.apply(name) == null) {
            return "environment variable '" + name + "' is not set";
        }
        return null;
    }

    private static String unknownReference(String reference, Set<String> earlier) {
        int dot = reference.indexOf('.');
        if (dot <= 0 || dot == reference.length() - 1) {
            return "expected ${ref:<element id>.<field>}";
        }
        String id = reference.substring(0, dot);
        if (!earlier.contains(id)) {
            return "no element with id " + id + " runs earlier in the scenario";
        }
        return null;
    }

    private ExecutableStep plan(ScenarioDefinition scenario, StepDefinition step, Map<String, Element> dictionary,
                                ElementIndex index, String executorName, String executorType,
                                List<String> problems) {
        String where = where(scenario) + ", step '" + step.name() + "'";
        if (step.name() == null || step.name().isBlank()) {
            problems.add(where(scenario) + " has a step without a name");
        }
        if (step.items().isEmpty()) {
            problems.add(where + " has no elements");
        }
        List<Element> elements = new ArrayList<>();
        for (StepItem item : step.items()) {
            Element element;
            if (item instanceof InlineElement inline) {
                element = inline(scenario, step, inline, index);
            } else {
                element = reference(scenario, step, (ElementRef) item, dictionary, index, where, problems);
            }
            if (element == null) {
                continue;
            }
            validateAction(element, executorName, executorType, where, problems);
            elements.add(element);
        }
        Map<String, String> variables = new LinkedHashMap<>(scenario.variables());
        variables.putAll(step.variables());
        return new ExecutableStep(step.name(), elements, variables);
    }

    private Element inline(ScenarioDefinition scenario, StepDefinition step, InlineElement inline, ElementIndex index) {
        if (index != null && inline.name() != null
                && index.find(scenario.name(), step.name(), inline.name()).isPresent()) {
            logger.info("scenario '" + scenario.name() + "', step '" + step.name() + "': the inline element '"
                    + inline.name() + "' is used instead of the one in the element source");
        }
        return forStep(inline.element(), scenario, step);
    }

    private Element reference(ScenarioDefinition scenario, StepDefinition step, ElementRef ref,
                              Map<String, Element> dictionary, ElementIndex index, String where,
                              List<String> problems) {
        Element local = dictionary.get(ref.name());
        if (local != null) {
            return forStep(local, scenario, step);
        }
        return index.find(scenario.name(), step.name(), ref.name()).orElseGet(() -> {
            problems.add(where + ": no element named '" + ref.name() + "'. Defined for this step: "
                    + index.definedNames(scenario.name(), step.name()));
            return null;
        });
    }

    // Inline elements are templates: each use is a copy that belongs to the step that uses it
    private static Element forStep(Element template, ScenarioDefinition scenario, StepDefinition step) {
        Element copy = template.copy();
        copy.setScenario(scenario.name());
        copy.setStep(step.name());
        return copy;
    }

    private void validateAction(Element element, String executorName, String executorType, String where,
                                List<String> problems) {
        String name = "element '" + element.getName() + "'";
        if (element.getActionType() == null || element.getActionType().isBlank()) {
            problems.add(where + ", " + name + " has no action");
        } else if (executorType != null && actions.find(executorType, element.getActionType()).isEmpty()) {
            problems.add(where + ", " + name + ": "
                    + actions.describeUnknown(executorName, executorType, element.getActionType()));
        }
    }

    // The scenario-level and the named step-level inline elements; a name can be defined only once
    private Map<String, Element> dictionary(ScenarioDefinition scenario, List<String> problems) {
        Map<String, Element> dictionary = new LinkedHashMap<>();
        List<InlineElement> inlines = new ArrayList<>(scenario.elements());
        scenario.steps().forEach(step -> step.items().stream().filter(InlineElement.class::isInstance)
                .map(InlineElement.class::cast).forEach(inlines::add));
        for (InlineElement inline : inlines) {
            if (inline.name() == null) {
                continue;
            }
            if (dictionary.putIfAbsent(inline.name(), inline.element()) != null) {
                problems.add(where(scenario) + ": the inline element '" + inline.name() + "' is defined twice");
            }
        }
        return dictionary;
    }

    private static Stream<String> references(ScenarioDefinition scenario) {
        return scenario.steps().stream().flatMap(step -> step.items().stream())
                .filter(ElementRef.class::isInstance).map(item -> ((ElementRef) item).name());
    }

    private String executorName(ScenarioDefinition scenario, String where, List<String> problems) {
        Map<String, Environment.Executor> defined = environment.getExecutor();
        String name = scenario.executor().name();
        if (name == null) {
            if (defined != null && defined.size() == 1) {
                return defined.keySet().iterator().next();
            }
            problems.add(where + " names no executor and the environment file defines "
                    + (defined == null || defined.isEmpty() ? "none" : "several: " + new TreeSet<>(defined.keySet())));
            return null;
        }
        if (defined == null || !defined.containsKey(name)) {
            problems.add(where + ": executor '" + name + "' is not defined in the environment file. Defined: "
                    + (defined == null ? "[]" : new TreeSet<>(defined.keySet())));
            return null;
        }
        return name;
    }

    private String executorType(String executorName, String where, List<String> problems) {
        if (executorName == null) {
            return null;
        }
        try {
            ExecutorPlugin plugin = executors.resolve(environment, executorName);
            return plugin.type();
        } catch (ExecutorException e) {
            problems.add(where + ": " + e.getMessage());
            return null;
        }
    }

    private static String where(ScenarioDefinition scenario) {
        return (scenario.origin().location() == null ? "" : scenario.origin() + ": ")
                + "scenario '" + scenario.name() + "'";
    }

}
