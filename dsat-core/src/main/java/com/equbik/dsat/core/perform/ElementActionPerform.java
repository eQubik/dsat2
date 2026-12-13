package com.equbik.dsat.core.perform;

import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.RunListener;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.legacy.StatusMessage;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.core.actions.ActionRegistry;
import com.equbik.dsat.core.context.SecretMasker;
import com.equbik.dsat.core.context.Substitution;
import com.equbik.dsat.core.perform.exceptions.ElementActionException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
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
        this(execution, element, variables, status, scenario, new ActionRegistry());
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
        ActionResult result = new ActionResult().forElement(element.getId(), element.getName(),
                ActionRegistry.plainName(action));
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
        logger.info("Result is: " + SecretMasker.of(scenario).mask(result.toString()));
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
        // Actions and providers see the plain name, the qualifier was only needed for resolving
        substituted.setActionType(ActionRegistry.plainName(substituted.getActionType()));
        try {
            Element prepared = registered.prepare(substituted, context(substituted));
            return registered.factory().get().execute(context(prepared));
        } catch (RuntimeException | AssertionError e) {
            // An action may throw instead of returning failed(...): the same Failed result (9.5d), the next
            // elements are skipped. AssertionError is what assertion libraries throw, so it is a failed check;
            // other Errors escape. A name that does not resolve or a placeholder that does not substitute still
            // throws above: they are not the action's failure
            logger.warning("Action " + action + " threw " + e.getClass().getName() + ": "
                    + SecretMasker.of(scenario).mask(e.getMessage()));
            String message = e.getMessage() == null ? e.getClass().getName() : e.getMessage();
            return com.equbik.dsat.api.ActionResult.of(Status.Failed, message,
                    Map.of("exception", e.getClass().getName()));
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
