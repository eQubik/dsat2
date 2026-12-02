package com.equbik.framework.perform;

import com.equbik.framework.executions.Execution;

/**
 * An Execution without a driver, for tests that never reach a real action.
 **/
public class StubExecution implements Execution {

    private final String type;

    public StubExecution(String type) {
        this.type = type;
    }

    @Override
    public String type() {
        return type;
    }

    @Override
    public void close() {
    }

}
