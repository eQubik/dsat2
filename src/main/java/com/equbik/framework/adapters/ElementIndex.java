package com.equbik.framework.adapters;

import com.equbik.framework.adapters.exceptions.AdapterException;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.models.input_models.Step;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class ElementIndex {

    /*
     * ElementIndex class is the one place that turns the rows read by an element source into the elements of each
     * scenario step. It indexes them by (scenario, step, name) and fails on a name that has no element, so a typo
     * can't make a step pass with fewer actions
     */

    private static final Logger logger = Logger.getLogger(ElementIndex.class.getName());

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

    public Adapter forScenario(Scenario scenario) {
        Map<String, List<Element>> stepElements = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (Step step : scenario.getSteps()) {
            stepElements.put(step.getStepName(), stepElements(scenario, step, problems));
        }
        if (!problems.isEmpty()) {
            String message = "Forming Step elements map skipped due to: " + String.join("; ", problems);
            logger.warning(message);
            throw new AdapterException(message);
        }
        return () -> stepElements;
    }

    private List<Element> stepElements(Scenario scenario, Step step, List<String> problems) {
        List<Element> result = new LinkedList<>();
        if (step.getElements() == null) {
            problems.add("scenario '" + scenario.getName() + "', step '" + step.getStepName() + "' has no elements list");
            return result;
        }
        for (String name : step.getElements()) {
            Element element = byKey.get(new Key(scenario.getName(), step.getStepName(), name));
            if (element == null) {
                problems.add("scenario '" + scenario.getName() + "', step '" + step.getStepName()
                        + "': no element named '" + name + "'. Defined for this step: "
                        + definedNames(scenario.getName(), step.getStepName()));
            } else {
                result.add(element);
            }
        }
        return result;
    }

    private List<String> definedNames(String scenario, String step) {
        return elements.stream()
                .filter(e -> Objects.equals(e.getScenario(), scenario) && Objects.equals(e.getStep(), step))
                .map(Element::getName)
                .distinct()
                .toList();
    }

}
