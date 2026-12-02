package com.equbik.framework.perform;

import com.equbik.dsat.api.ActionContext;
import com.equbik.framework.actions.ActionRegistry;
import com.equbik.framework.executions.Execution;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.input_models.Environment;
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
    private final Execution execution;
    private final Environment environment;
    private final Element element;
    private final Map<String, String> variables;
    private final String action;
    private final Status previousStatus;
    private final ActionRegistry registry;

    public ElementActionPerform(Execution execution, Environment environment, Element element,
                                Map<String, String> variables, Status status) {
        this(execution, environment, element, variables, status, ActionRegistry.builtIn());
    }

    public ElementActionPerform(Execution execution, Environment environment, Element element,
                                Map<String, String> variables, Status status, ActionRegistry registry) {
        this.execution = execution;
        this.environment = environment;
        this.element = element;
        this.variables = variables;
        this.action = element.getActionType();
        this.previousStatus = status;
        this.registry = registry;
        logger.info("Element action is being performed: " + this);
    }

    public ActionResult getAction() {
        ActionResult result = new ActionResult();
        if (previousStatus.equals(Status.Success) || previousStatus.equals(Status.Null)) {
            logger.fine("Previous result is: " + previousStatus + ". Continue performing...");
            return invokeAction(result);
        } else {
            return skippingPart(result);
        }
    }

    private ActionResult invokeAction(ActionResult result) {
        ActionRegistry.Registered registered = resolve();
        try {
            Element prepared = registered.prepare(element, context(element));
            com.equbik.dsat.api.ActionResult outcome = registered.factory().get().execute(context(prepared));
            result.additional(outcome.status(), outcome.message(), new LinkedHashMap<>(outcome.details()));
            logger.info("Result is: " + result);
            return result;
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
        return new LegacyActionContext(contextElement, execution, environment, variables);
    }

    private ActionResult skippingPart(ActionResult result) {
        StatusMessage statusMessage = new StatusMessage(Status.Skipped, element, action);
        logger.warning(element.getId() + " element action " + action + " is being skipped");
        return result.standard(Status.Skipped, statusMessage.getStatusMessage().trim());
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
