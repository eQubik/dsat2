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
    private Action actionType;
    private String code;
    private String value;
    private String relatedElement;
    //Free-form, plug-in specific parameters (decision 9.5c)
    private Map<String, String> attributes = new LinkedHashMap<>();

    public Element(Integer id, String scenario, String step, String name, String marker, Action actionType,
                   String code, String value, String relatedElement) {
        this(id, scenario, step, name, marker, actionType, code, value, relatedElement, new LinkedHashMap<>());
    }

    public Optional<String> attribute(String name) {
        return attributes == null ? Optional.empty() : Optional.ofNullable(attributes.get(name));
    }

    @Getter
    @Setter
    @AllArgsConstructor
    @Data
    public static class Action{

        private String actionName;
        private int actionType;

    }

}
