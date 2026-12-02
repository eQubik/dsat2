package com.equbik.framework.actions;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ActionProvider;
import com.equbik.dsat.api.DsatAction;
import com.equbik.framework.behavior.restassured.RestActions;
import com.equbik.framework.behavior.selenium.SeleniumActions;
import com.equbik.framework.models.element_model.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ActionRegistry {

    /*
     * ActionRegistry class resolves an action by its executor type and name only.
     * (executor, name) is unique: a duplicate from any two sources is an error
     */

    public record Registered(String executor, String name, Supplier<Action> factory, ActionProvider provider,
                             String origin) {

        public Element prepare(Element element, ActionContext context) {
            return provider == null ? element : provider.prepare(element, context);
        }

    }

    private static ActionRegistry builtIn;

    private final Map<String, Map<String, Registered>> byExecutor = new TreeMap<>();

    public static synchronized ActionRegistry builtIn() {
        if (builtIn == null) {
            ActionRegistry registry = new ActionRegistry();
            registry.register(new SeleniumActions());
            registry.register(new RestActions());
            builtIn = registry;
        }
        return builtIn;
    }

    public synchronized void register(ActionProvider provider) {
        for (Map.Entry<String, Supplier<Action>> entry : provider.actions().entrySet()) {
            add(new Registered(provider.executorType(), entry.getKey(), entry.getValue(), provider,
                    provider.getClass().getName()));
        }
    }

    public synchronized void register(Class<? extends Action> type) {
        DsatAction meta = type.getAnnotation(DsatAction.class);
        if (meta == null) {
            throw new IllegalArgumentException(type.getName() + " is not annotated with @DsatAction");
        }
        add(new Registered(meta.executor(), meta.name(), () -> instantiate(type), null, type.getName()));
    }

    public synchronized void register(String executor, String name, Supplier<Action> factory, String origin) {
        add(new Registered(executor, name, factory, null, origin));
    }

    public synchronized Optional<Registered> find(String executor, String name) {
        Map<String, Registered> actions = byExecutor.get(executor);
        return actions == null ? Optional.empty() : Optional.ofNullable(actions.get(name));
    }

    public synchronized List<String> names(String executor) {
        Map<String, Registered> actions = byExecutor.get(executor);
        return actions == null ? List.of() : List.copyOf(actions.keySet());
    }

    /**
     * Message for an action that cannot be resolved for the given executor type (decision 9.5f).
     **/
    public synchronized String describeUnknown(String executor, String name) {
        StringBuilder message = new StringBuilder("unknown action '" + name + "' for executor '" + executor
                + "'. Known: " + String.join(", ", names(executor)));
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
