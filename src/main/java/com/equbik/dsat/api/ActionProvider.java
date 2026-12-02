package com.equbik.dsat.api;

import com.equbik.framework.models.element_model.Element;

import java.util.Map;
import java.util.function.Supplier;

/**
 * A bundle of actions registered by name, for executor plug-ins with many actions that need {@link #prepare}.
 * Single actions use {@link DsatAction} instead.
 **/
public interface ActionProvider {

    /**
     * Which sessions these actions need.
     **/
    String executorType();

    /**
     * "ClickElement" -> ClickElement::new
     **/
    Map<String, Supplier<Action>> actions();

    default Element prepare(Element element, ActionContext context) {
        return element;
    }

}
