package com.equbik.dsat.api.testing;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ActionResult;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.ExecutionInfo;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Runs one {@link Action} on one {@link Element} without a browser, an environment file or the engine (decision 9.5e).
 * It builds the {@link ActionContext} around a fake {@link ExecutorSession}; nothing is substituted and an exception
 * thrown by the action reaches the test (the engine would turn it into a Failed result).
 **/
public final class ActionTestKit {

    private final ExecutorSession session;
    private final Map<String, String> variables = new LinkedHashMap<>();
    private final Map<Class<?>, Object> services = new LinkedHashMap<>();
    private ScenarioContext scenario = new MapScenarioContext();

    private ActionTestKit(ExecutorSession session) {
        this.session = session;
    }

    public static ActionTestKit with(ExecutorSession session) {
        return new ActionTestKit(session);
    }

    public static ActionTestKit forExecutor(String executorType) {
        return new ActionTestKit(new StubExecution(executorType));
    }

    public ActionTestKit variable(String name, String value) {
        variables.put(name, value);
        return this;
    }

    public ActionTestKit scenario(ScenarioContext scenario) {
        this.scenario = scenario;
        return this;
    }

    public <T> ActionTestKit service(Class<T> type, T service) {
        services.put(type, service);
        return this;
    }

    public ScenarioContext scenario() {
        return scenario;
    }

    public ActionResult run(Action action, Element element) {
        return action.execute(new ActionContext() {
            @Override
            public Element element() {
                return element;
            }

            @Override
            public <S extends ExecutorSession> S session(Class<S> type) {
                return type.cast(session);
            }

            @Override
            public ScenarioContext scenario() {
                return scenario;
            }

            @Override
            public Map<String, String> variables() {
                return variables;
            }

            @Override
            public ExecutionInfo info() {
                return new ExecutionInfo(element.getScenario(), element.getStep(), element.getName(), session.type());
            }

            @Override
            public <T> Optional<T> service(Class<T> type) {
                return Optional.ofNullable(type.cast(services.get(type)));
            }
        });
    }

}
