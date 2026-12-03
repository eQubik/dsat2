package com.equbik.dsat.api;

/**
 * Executor of a scenario: the key of an executor entry in the environment file (decision 8.3). The name may be
 * null when the scenario leaves it out; that is allowed only if the environment defines exactly one executor.
 **/
public record ExecutorRef(String name) {
}
