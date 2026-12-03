package com.equbik.framework.adapters;

import com.equbik.framework.models.element_model.Element;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class ElementIndex {

    /*
     * ElementIndex class indexes the rows read by an element source by (scenario, step, name). The planner
     * looks the names of the scenarios up here and fails on a name that has no element, so a typo
     * can't make a step pass with fewer actions
     */

    private record Key(String scenario, String step, String name) {
    }

    private final List<Element> elements;
    private final Map<Key, Element> byKey = new LinkedHashMap<>();

    public ElementIndex(List<Element> elements) {
        this.elements = List.copyOf(elements);
        for (Element element : elements) {
            // The first row wins, as it always did
            byKey.putIfAbsent(new Key(element.getScenario(), element.getStep(), element.getName()), element);
        }
    }

    public Optional<Element> find(String scenario, String step, String name) {
        return Optional.ofNullable(byKey.get(new Key(scenario, step, name)));
    }

    public List<String> definedNames(String scenario, String step) {
        return elements.stream()
                .filter(e -> Objects.equals(e.getScenario(), scenario) && Objects.equals(e.getStep(), step))
                .map(Element::getName)
                .distinct()
                .toList();
    }

}
