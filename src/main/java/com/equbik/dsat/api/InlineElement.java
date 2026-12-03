package com.equbik.dsat.api;

import com.equbik.framework.models.element_model.Element;

/**
 * An element defined in the input itself. It is used as written and the element source is not consulted for it
 * (decision 8.4). A named one can be referenced by name from any step of the same scenario.
 **/
public record InlineElement(Element element) implements StepItem {

    public String name() {
        return element.getName();
    }

}
