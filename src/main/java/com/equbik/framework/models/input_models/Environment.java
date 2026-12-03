package com.equbik.framework.models.input_models;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.*;

import java.util.List;
import java.util.Map;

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
public class Environment {

    /*
     * Environment class represents environment settings
     */

    private Map<String, Executor> executor;
    private Adapter adapter;
    //Absent: the built-in JSON report is written. Present (even empty): exactly these reports
    private List<Report> reports;

    /*
     * Adapter keeps the element source section as it is written: the value of its "adapter" key (the source type)
     * and the raw JSON node. The element source plug-in of that type binds the node to its own config class
     */
    @Getter
    @EqualsAndHashCode
    @ToString
    public static class Adapter{
        private final String type;
        private final JsonNode raw;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public Adapter(JsonNode raw){
            this.raw = raw;
            this.type = raw.hasNonNull("adapter") ? raw.get("adapter").asText() : null;
        }
    }

    /*
     * Executor keeps an executor entry as it is written: its type and the raw JSON node.
     * The executor plug-in of that type binds the node to its own config class
     */
    @Getter
    @EqualsAndHashCode
    @ToString
    public static class Executor{
        private final String type;
        private final JsonNode raw;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public Executor(JsonNode raw){
            this.raw = raw;
            this.type = raw.hasNonNull("type") ? raw.get("type").asText() : null;
        }
    }

    /*
     * Report keeps an entry of the reports section as it is written: its type and the raw JSON node.
     * The reporter plug-in of that type binds the node to its own config class
     */
    @Getter
    @EqualsAndHashCode
    @ToString
    public static class Report{

        private final String type;
        private final JsonNode raw;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public Report(JsonNode raw){
            this.raw = raw;
            this.type = raw.hasNonNull("type") ? raw.get("type").asText() : null;
        }
    }

}
