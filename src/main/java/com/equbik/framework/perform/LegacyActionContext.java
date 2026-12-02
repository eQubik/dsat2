package com.equbik.framework.perform;

import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ExecutionInfo;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.input_models.Environment;

import java.util.Map;
import java.util.Optional;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

class LegacyActionContext implements ActionContext {

    /*
     * LegacyActionContext class gives the actions access to what ElementActionPerform already has.
     * The Environment is exposed as a service until the executors get their own config (step 3)
     */

    private final Element element;
    private final ExecutorSession session;
    private final Environment environment;
    private final Map<String, String> variables;

    LegacyActionContext(Element element, ExecutorSession session, Environment environment, Map<String, String> variables) {
        this.element = element;
        this.session = session;
        this.environment = environment;
        this.variables = variables;
    }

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
        throw new UnsupportedOperationException("ScenarioContext is not available yet");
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
        return type.isInstance(environment) ? Optional.of(type.cast(environment)) : Optional.empty();
    }

}
