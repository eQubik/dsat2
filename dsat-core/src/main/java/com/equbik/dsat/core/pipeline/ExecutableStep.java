package com.equbik.dsat.core.pipeline;

import com.equbik.dsat.api.Element;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A step that is resolved and validated: every element is known and its action exists.
 **/
public record ExecutableStep(String name, List<Element> elements, Map<String, String> variables) {

    public ExecutableStep {
        elements = List.copyOf(elements);
        variables = Collections.unmodifiableMap(new LinkedHashMap<>(variables));
    }

}
