package com.equbik.framework.perform;

import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ExecutionInfo;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.models.element_model.Element;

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
     * No services are available until the plug-in work of a later step
     */

    private final Element element;
    private final ExecutorSession session;
    private final Map<String, String> variables;
    private final ScenarioContext scenario;

    LegacyActionContext(Element element, ExecutorSession session, Map<String, String> variables,
                        ScenarioContext scenario) {
        this.element = element;
        this.session = session;
        this.variables = variables;
        this.scenario = scenario;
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
        return Optional.empty();
    }

}
