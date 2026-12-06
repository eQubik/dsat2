package com.equbik.dsat.core.reports;

import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.SuiteInfo;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.results.ScenarioResult;
import com.equbik.dsat.api.results.StepResult;
import com.equbik.dsat.api.results.SuiteResult;

import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class CompositeRunListener implements RunListener {

    /*
     * CompositeRunListener class passes every event to all listeners in order. A listener that throws is logged
     * and does not stop the other listeners or the run: a broken report must not lose the results
     */

    private static final Logger logger = Logger.getLogger(CompositeRunListener.class.getName());
    private final List<RunListener> listeners;

    public CompositeRunListener(List<RunListener> listeners) {
        this.listeners = List.copyOf(listeners);
    }

    @Override
    public void suiteStarted(SuiteInfo suite) {
        each("suiteStarted", listener -> listener.suiteStarted(suite));
    }

    @Override
    public void scenarioStarted(String scenarioName) {
        each("scenarioStarted", listener -> listener.scenarioStarted(scenarioName));
    }

    @Override
    public void stepStarted(String scenarioName, String stepName) {
        each("stepStarted", listener -> listener.stepStarted(scenarioName, stepName));
    }

    @Override
    public void stepFinished(StepResult result) {
        each("stepFinished", listener -> listener.stepFinished(result));
    }

    @Override
    public void scenarioFinished(ScenarioResult result) {
        each("scenarioFinished", listener -> listener.scenarioFinished(result));
    }

    @Override
    public void actionFinished(com.equbik.dsat.api.ActionResult result, Element element) {
        each("actionFinished", listener -> listener.actionFinished(result, element));
    }

    @Override
    public void suiteFinished(SuiteResult result) {
        each("suiteFinished", listener -> listener.suiteFinished(result));
    }

    private void each(String event, Consumer<RunListener> call) {
        for (RunListener listener : listeners) {
            try {
                call.accept(listener);
            } catch (RuntimeException e) {
                logger.warning("Listener " + listener.getClass().getName() + " failed on " + event + ": " + e);
            }
        }
    }

}
