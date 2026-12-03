package com.equbik.dsat.restassured.actions;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ActionProvider;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.ElementData;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.legacy.Execution;
import com.equbik.dsat.api.legacy.LegacyBridge;
import com.equbik.dsat.api.legacy.TakeAction;
import com.equbik.dsat.restassured.RestAssuredSetup;

import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class RestActions implements ActionProvider {

    /*
     * RestActions class registers the existing RestAssured action classes by their simple names.
     * Its prepare step appends the related element's id (or the value, when the action has no related element)
     * to the marker of the element copy
     */

    private static final String GET = GETRequest.class.getSimpleName();
    private static final String PUT = PUTRequest.class.getSimpleName();
    private static final String DELETE = DELETERequest.class.getSimpleName();
    private static final String SET_GLOBAL_HEADER = SetGlobalHeader.class.getSimpleName();
    private static final Logger logger = Logger.getLogger(RestActions.class.getName());
    private final Map<String, Supplier<Action>> actions = new TreeMap<>();

    public RestActions() {
        add(DELETERequest.class);
        add(GETRequest.class);
        add(POSTRequest.class);
        add(PUTRequest.class);
        add(SetGlobalHeader.class);
    }

    @Override
    public String executorType() {
        return "restassured";
    }

    @Override
    public Map<String, Supplier<Action>> actions() {
        return actions;
    }

    @Override
    public Element prepare(Element element, ActionContext context) {
        String related = element.getRelatedElement();
        if (related != null) {
            relate(element, context.scenario(), related);
        } else if (appendsValue(element.getActionType()) && notEmpty(element.getValue())) {
            element.setMarker(element.getMarker() + "/" + element.getValue());
            logger.fine(element.getId() + " element is preconfigured: " + element.getMarker());
        }
        return element;
    }

    // The element works on a copy, so it is safe to change it
    private void relate(Element element, ScenarioContext scenario, String related) {
        if (SET_GLOBAL_HEADER.equals(element.getActionType())) {
            scenario.get(ElementData.key(related, ElementData.VALUE), String.class).ifPresent(element::setValue);
            return;
        }
        Optional<Integer> id = scenario.get(ElementData.key(related, ElementData.ID), Integer.class);
        if (id.isPresent()) {
            element.setMarker(element.getMarker() + "/" + id.get());
            logger.fine(element.getId() + " element is preconfigured: " + element.getMarker());
        } else {
            logger.fine(element.getId() + " element won't preconfigured on demand");
        }
    }

    private static boolean appendsValue(String actionType) {
        return GET.equals(actionType) || PUT.equals(actionType) || DELETE.equals(actionType);
    }

    private static boolean notEmpty(String text) {
        return text != null && !text.isEmpty();
    }

    // Legacy shape: (Execution, Element[, ScenarioContext])
    private void add(Class<? extends TakeAction> type) {
        actions.put(type.getSimpleName(), LegacyBridge.bridge(type, new Class<?>[]{Execution.class, Element.class},
                context -> new Object[]{context.session(RestAssuredSetup.class), context.element()}));
    }

}
