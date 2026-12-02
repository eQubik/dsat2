package com.equbik.framework.behavior.restassured;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ActionProvider;
import com.equbik.framework.behavior.LegacyBridge;
import com.equbik.framework.behavior.TakeAction;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.services.StaticVariables;

import java.util.Map;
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
     * RestActions class registers the existing RestAssured action classes by their simple names
     * and appends the related element's id to the marker before execution
     */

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
        if (element.getRelatedElement() != null) {
            StaticVariables.isConfigured.putIfAbsent(element, false);
            if (StaticVariables.isConfigured.get(element).equals(false)) {
                try {
                    int relatedId = StaticVariables.ids.get(element.getRelatedElement());
                    element.setMarker(element.getMarker() + "/" + relatedId);
                    StaticVariables.isConfigured.put(element, true);
                    logger.fine(element.getId() + " element is preconfigured: " + element.getMarker());
                } catch (Exception e) {
                    logger.fine(element.getId() + " element won't preconfigured on demand");
                }
                logger.fine(element.getId() + " element is preconfigured: " + element.getMarker());
            }
        }
        return element;
    }

    private void add(Class<? extends TakeAction> type) {
        actions.put(type.getSimpleName(), LegacyBridge.restAssured(type));
    }

}
