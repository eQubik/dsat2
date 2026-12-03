package com.equbik.framework.perform;

import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.actions.ActionRegistry;
import com.equbik.framework.context.Substitution;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.output_models.ActionResult;
import com.equbik.framework.perform.exceptions.ElementActionException;
import com.equbik.framework.services.StatusMessage;
import com.equbik.framework.services.dictionaries.Status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class ElementActionPerform {

    /*
     * ElementActionPerform class is used to find the Action by the Execution type and the action name,
     * prepare the element and execute it
     */

    private static final Logger logger = Logger.getLogger(ElementActionPerform.class.getName());
    private final ExecutorSession execution;
    private final Element element;
    private final Map<String, String> variables;
    private final ScenarioContext scenario;
    private final String action;
    private final Status previousStatus;
    private final ActionRegistry registry;
    private final RunListener listener;

    public ElementActionPerform(ExecutorSession execution, Element element,
                                Map<String, String> variables, Status status, ScenarioContext scenario) {
        this(execution, element, variables, status, scenario, ActionRegistry.builtIn());
    }

    public ElementActionPerform(ExecutorSession execution, Element element,
                                Map<String, String> variables, Status status, ScenarioContext scenario,
                                ActionRegistry registry) {
        this(execution, element, variables, status, scenario, registry, RunListener.none());
    }

    public ElementActionPerform(ExecutorSession execution, Element element,
                                Map<String, String> variables, Status status, ScenarioContext scenario,
                                ActionRegistry registry, RunListener listener) {
        this.execution = execution;
        this.element = element;
        this.variables = variables;
        this.scenario = scenario;
        this.action = element.getActionType();
        this.previousStatus = status;
        this.registry = registry;
        this.listener = listener;
        logger.info("Element action is being performed: " + this);
    }

    public ActionResult getAction() {
        ActionResult result = new ActionResult();
        com.equbik.dsat.api.ActionResult outcome;
        try {
            if (previousStatus.equals(Status.Success) || previousStatus.equals(Status.Null)) {
                logger.fine("Previous result is: " + previousStatus + ". Continue performing...");
                outcome = invokeAction();
            } else {
                outcome = skippingPart();
            }
        } catch (RuntimeException e) {
            // The scenario is aborted by this exception, but the listeners still hear about the element
            notifyFinished(com.equbik.dsat.api.ActionResult.of(Status.Failed, e.getMessage(),
                    Map.of("exception", e.getClass().getName())));
            throw e;
        }
        result.additional(outcome.status(), outcome.message(), new LinkedHashMap<>(outcome.details()));
        logger.info("Result is: " + result);
        notifyFinished(outcome);
        return result;
    }

    // The listener gets a copy of the template: placeholders are not substituted, so secrets are not handed out
    private void notifyFinished(com.equbik.dsat.api.ActionResult outcome) {
        listener.actionFinished(outcome, element.copy());
    }

    private com.equbik.dsat.api.ActionResult invokeAction() {
        ActionRegistry.Registered registered = resolve();
        // The template element stays untouched: substitution and prepare work on a copy
        Element substituted = new Substitution(variables, scenario).apply(element);
        try {
            Element prepared = registered.prepare(substituted, context(substituted));
            return registered.factory().get().execute(context(prepared));
        } catch (RuntimeException e) {
            logger.warning("Action invocation failure. Execution is being Skipped.");
            throw new ElementActionException("Action invocation failure: " + e.getMessage());
        }
    }

    private ActionRegistry.Registered resolve() {
        return registry.find(execution.type(), action).orElseThrow(() -> {
            String message = "scenario " + element.getScenario() + ", step " + element.getStep() + ", element "
                    + element.getName() + " (id " + element.getId() + "): "
                    + registry.describeUnknown(execution.type(), action);
            logger.warning(message + ". Execution is being Skipped.");
            return new ElementActionException(message);
        });
    }

    private ActionContext context(Element contextElement) {
        return new LegacyActionContext(contextElement, execution, variables, scenario);
    }

    private com.equbik.dsat.api.ActionResult skippingPart() {
        StatusMessage statusMessage = new StatusMessage(Status.Skipped, element, action);
        logger.warning(element.getId() + " element action " + action + " is being skipped");
        return com.equbik.dsat.api.ActionResult.of(Status.Skipped, statusMessage.getStatusMessage().trim(), Map.of());
    }

    @Override
    public String toString() {
        return "ElementActionPerform{" +
                "execution='" + execution.getClass().getSimpleName() + '\'' +
                ", element=" + element +
                ", action='" + action + '\'' +
                '}';
    }

}
