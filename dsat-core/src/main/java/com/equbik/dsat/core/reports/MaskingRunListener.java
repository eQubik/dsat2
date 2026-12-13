package com.equbik.dsat.core.reports;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.SuiteInfo;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.results.ScenarioResult;
import com.equbik.dsat.api.results.StepResult;
import com.equbik.dsat.api.results.SuiteResult;
import com.equbik.dsat.core.context.SecretMasker;

import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.Map;
import java.util.function.Function;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class MaskingRunListener implements RunListener {

    /*
     * MaskingRunListener class hands the events to another listener with the secrets of the run hidden in every text
     * of the results. It works on copies: the results of the run and what other listeners get are not touched. Every
     * listener of the run is wrapped with it (the report entry with "mask": false and a listener added with masking
     * off are the exceptions), so a reporter does not have to mask anything itself
     */

    private final RunListener delegate;
    private final SecretMasker masker;

    public MaskingRunListener(RunListener delegate, SecretMasker masker) {
        this.delegate = delegate;
        this.masker = masker;
    }

    @Override
    public void suiteStarted(SuiteInfo suite) {
        delegate.suiteStarted(suite);
    }

    @Override
    public void scenarioStarted(String scenarioName) {
        delegate.scenarioStarted(masker.mask(scenarioName));
    }

    @Override
    public void stepStarted(String scenarioName, String stepName) {
        delegate.stepStarted(masker.mask(scenarioName), masker.mask(stepName));
    }

    @Override
    public void stepFinished(StepResult result) {
        delegate.stepFinished(masked(result));
    }

    @Override
    public void scenarioFinished(ScenarioResult result) {
        delegate.scenarioFinished(masked(result));
    }

    @Override
    public void actionFinished(com.equbik.dsat.api.ActionResult result, Element element) {
        delegate.actionFinished(masked(result), element);
    }

    @Override
    public void suiteFinished(SuiteResult result) {
        delegate.suiteFinished(masked(result));
    }

    private com.equbik.dsat.api.ActionResult masked(com.equbik.dsat.api.ActionResult result) {
        if (masker.isEmpty() || result == null) {
            return result;
        }
        Map<String, String> details = new LinkedHashMap<>();
        result.details().forEach((name, value) -> details.put(name, masker.mask(value)));
        return com.equbik.dsat.api.ActionResult.of(result.status(), masker.mask(result.message()), details);
    }

    private ActionResult masked(ActionResult result) {
        if (masker.isEmpty() || result == null) {
            return result;
        }
        ActionResult copy = new ActionResult();
        copy.setStatus(result.getStatus());
        copy.forElement(result.getElementId(), masker.mask(result.getElementName()),
                masker.mask(result.getActionName()));
        copy.setTransaction(result.getTransaction());
        copy.setStartTime(result.getStartTime());
        copy.setEndTime(result.getEndTime());
        result.getExecutionContent().forEach((name, value) -> copy.getExecutionContent().put(name, masker.mask(value)));
        return copy;
    }

    private StepResult masked(StepResult result) {
        if (masker.isEmpty() || result == null) {
            return result;
        }
        return new StepResult(masker.mask(result.getStepName()), all(result.getActionResultsList(), this::masked),
                result.getStartTime(), result.getEndTime());
    }

    private ScenarioResult masked(ScenarioResult result) {
        if (masker.isEmpty() || result == null) {
            return result;
        }
        return new ScenarioResult(masker.mask(result.getScenarioName()), all(result.getStepResultsList(), this::masked),
                result.getStartTime(), result.getEndTime());
    }

    private SuiteResult masked(SuiteResult result) {
        if (masker.isEmpty() || result == null) {
            return result;
        }
        return new SuiteResult(masker.mask(result.getSuiteName()), all(result.getScenarioResultsList(), this::masked),
                result.getStartTime(), result.getEndTime());
    }

    private static <T> LinkedList<T> all(LinkedList<T> items, Function<T, T> mask) {
        if (items == null) {
            return null;
        }
        LinkedList<T> copy = new LinkedList<>();
        items.forEach(item -> copy.add(mask.apply(item)));
        return copy;
    }

}
