package com.equbik.framework.models.element_model;

import lombok.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Data
public class Element {

    /*
     * Element class represents element described in Adapter implementation(csv file or any other data structure)
     */

    private Integer id;
    private String scenario;
    private String step;
    private String name;
    private String marker;
    //Raw action name from the data source, resolved by the action registry (e.g. "ClickElement")
    private String actionType;
    private String code;
    private String value;
    private String relatedElement;
    //Free-form, plug-in specific parameters (decision 9.5c)
    private Map<String, String> attributes = new LinkedHashMap<>();

    public Element(Integer id, String scenario, String step, String name, String marker, String actionType,
                   String code, String value, String relatedElement) {
        this(id, scenario, step, name, marker, actionType, code, value, relatedElement, new LinkedHashMap<>());
    }

    //Substitution works on a copy, so the element loaded from the source stays a template
    public Element copy() {
        return new Element(id, scenario, step, name, marker, actionType, code, value, relatedElement,
                attributes == null ? new LinkedHashMap<>() : new LinkedHashMap<>(attributes));
    }

    public Optional<String> attribute(String name) {
        return attributes == null ? Optional.empty() : Optional.ofNullable(attributes.get(name));
    }

}
