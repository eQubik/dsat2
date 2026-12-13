package com.equbik.dsat.api;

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
     * Reserved: extension point for optional services (logger, clock, artifact store, ...). The engine provides
     * none yet, so this is always empty at run time. {@code ActionTestKit.service(...)} can hand one out in a test;
     * an action must not depend on it, or its test passes on something production never provides.
     **/
    <T> Optional<T> service(Class<T> type);

}
