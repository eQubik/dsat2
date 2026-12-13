package com.equbik.dsat.core.actions;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ActionProvider;
import com.equbik.dsat.api.DsatAction;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.core.plugins.CodeSources;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ActionRegistry {

    /*
     * ActionRegistry class resolves an action by its executor type and name only; the name may be qualified with
     * the executor type ("selenium:ClickElement"), which must be the executor of the scenario.
     * (executor, name) is unique: a duplicate from any two sources is an error
     */

    public record Registered(String executor, String name, Supplier<Action> factory, ActionProvider provider,
                             String origin) {

        public Element prepare(Element element, ActionContext context) {
            return provider == null ? element : provider.prepare(element, context);
        }

    }

    private final Map<String, Map<String, Registered>> byExecutor = new TreeMap<>();

    public synchronized void register(ActionProvider provider) {
        for (Map.Entry<String, Supplier<Action>> entry : provider.actions().entrySet()) {
            add(new Registered(provider.executorType(), entry.getKey(), entry.getValue(), provider,
                    CodeSources.describe(provider.getClass())));
        }
    }

    public synchronized void register(Class<? extends Action> type) {
        DsatAction meta = type.getAnnotation(DsatAction.class);
        if (meta == null) {
            throw new IllegalArgumentException(CodeSources.describe(type) + " is not annotated with @DsatAction");
        }
        add(new Registered(meta.executor(), meta.name(), () -> instantiate(type), null, CodeSources.describe(type)));
    }

    public synchronized void register(String executor, String name, Supplier<Action> factory, String origin) {
        add(new Registered(executor, name, factory, null, origin));
    }

    /**
     * Every registered action, by executor and name.
     **/
    public synchronized List<Registered> all() {
        return byExecutor.values().stream().flatMap(actions -> actions.values().stream()).toList();
    }

    /**
     * Finds an action of the executor. The name may be qualified ("selenium:ClickElement"); the qualifier must
     * then be the executor itself.
     **/
    public synchronized Optional<Registered> find(String executor, String name) {
        Map<String, Registered> actions = byExecutor.get(executor);
        if (actions == null || name == null) {
            return Optional.empty();
        }
        int colon = name.indexOf(':');
        if (colon < 0) {
            return Optional.ofNullable(actions.get(name));
        }
        return name.substring(0, colon).equals(executor)
                ? Optional.ofNullable(actions.get(name.substring(colon + 1))) : Optional.empty();
    }

    public synchronized List<String> names(String executor) {
        Map<String, Registered> actions = byExecutor.get(executor);
        return actions == null ? List.of() : List.copyOf(actions.keySet());
    }

    /**
     * The action name without its executor qualifier ("selenium:ClickElement" is "ClickElement").
     **/
    public static String plainName(String name) {
        return name == null ? null : name.substring(name.indexOf(':') + 1);
    }

    /**
     * Message for an action that cannot be resolved for the given executor type (decision 9.5f).
     **/
    public String describeUnknown(String executor, String name) {
        return describeUnknown(executor, executor, name);
    }

    /**
     * Same message for a scenario whose executor has the environment key {@code executorName}: the executor is shown
     * as {@code 'web' (selenium)}, or as {@code 'selenium'} when the key equals the type.
     **/
    public synchronized String describeUnknown(String executorName, String executor, String name) {
        String label = executorName == null || executorName.equals(executor)
                ? "'" + executor + "'" : "'" + executorName + "' (" + executor + ")";
        int colon = name == null ? -1 : name.indexOf(':');
        if (colon >= 0) {
            String qualifier = name.substring(0, colon);
            String plain = name.substring(colon + 1);
            if (!qualifier.equals(executor)) {
                return "action '" + name + "' is qualified with executor '" + qualifier
                        + "' but the scenario uses executor " + label + ". Known for " + label + ": "
                        + String.join(", ", names(executor));
            }
            return describeUnknown(executorName, executor, plain);
        }
        StringBuilder message = new StringBuilder("unknown action '" + name + "' for executor " + label
                + ". Known: " + String.join(", ", names(executor)));
        if (name != null && name.matches("\\d+")) {
            message.append(". Numeric action codes are not supported, use an action name");
        }
        List<String> elsewhere = new ArrayList<>();
        for (Map.Entry<String, Map<String, Registered>> entry : byExecutor.entrySet()) {
            if (!entry.getKey().equals(executor) && entry.getValue().containsKey(name)) {
                elsewhere.add("'" + entry.getKey() + "'");
            }
        }
        if (!elsewhere.isEmpty()) {
            message.append(". '").append(name).append("' exists for executor ")
                    .append(elsewhere.stream().collect(Collectors.joining(", ")));
        }
        return message.toString();
    }

    private void add(Registered registered) {
        Map<String, Registered> actions = byExecutor.computeIfAbsent(registered.executor(), k -> new TreeMap<>());
        Registered existing = actions.get(registered.name());
        if (existing != null) {
            if (existing.origin().equals(registered.origin())) {
                return;
            }
            throw new IllegalStateException("duplicate action " + registered.executor() + ":" + registered.name()
                    + ": " + existing.origin() + " and " + registered.origin());
        }
        actions.put(registered.name(), registered);
    }

    private static Action instantiate(Class<? extends Action> type) {
        try {
            return type.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Can't create action " + type.getName() + ": " + e, e);
        }
    }

}
