package com.equbik.framework.models.input_models;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.*;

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

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class Adapter{
        private String adapter;
        @JsonProperty("adapter_path")
        private String adapterPath;
        private String table;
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

}
