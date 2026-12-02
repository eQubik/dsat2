package com.equbik.dsat.api;

import com.equbik.framework.models.element_model.Element;

import java.util.Map;
import java.util.Optional;

/**
 * Everything an {@link Action} may touch while it runs.
 **/
public interface ActionContext {

    /**
     * The element to act on, already substituted and prepared.
     **/
    Element element();

    <S extends ExecutorSession> S session(Class<S> type);

    ScenarioContext scenario();

    Map<String, String> variables();

    ExecutionInfo info();

    /**
     * Extension point for optional services: logger, clock, artifact store, ...
     **/
    <T> Optional<T> service(Class<T> type);

}
