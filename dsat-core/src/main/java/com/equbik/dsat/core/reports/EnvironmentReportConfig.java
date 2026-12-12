package com.equbik.dsat.core.reports;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.ReportConfig;
import com.equbik.dsat.core.models.input_models.Environment;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import java.util.Iterator;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class EnvironmentReportConfig implements ReportConfig {

    /*
     * EnvironmentReportConfig class gives a reporter plug-in the raw entry of the reports section. Text values
     * may use ${env:NAME}: it is resolved here, once, so the plug-in sees the final value and a missing
     * variable fails the build of the run with the report named
     */

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern ENV = Pattern.compile("\\$\\{env:([^}]*)\\}");

    private final String type;
    private final JsonNode raw;
    private final boolean masking;

    public EnvironmentReportConfig(Environment.Report entry, Function<String, String> environment) {
        this.type = entry.getType();
        this.raw = resolve(entry.getRaw(), environment);
        this.masking = masking(raw);
    }

    // Whether the run hides its secrets in what this report gets ("mask", on unless it is false); core does the
    // masking itself, the plug-in does not see this
    public boolean masking() {
        return masking;
    }
    private boolean masking(JsonNode node) {
        JsonNode value = node.get("mask");
        if (value == null || value.isNull()) {
            return true;
        }
        if (!value.isBoolean()) {
            throw new DsatException("Report '" + type + "': 'mask' has to be true or false, not " + value);
        }
        return value.asBoolean();
    }

    @Override
    public String type() {
        return type;
    }

    @Override
    public String get(String name) {
        JsonNode value = raw.get(name);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.isValueNode() ? value.asText() : value.toString();
    }

    @Override
    public <T> T as(Class<T> configClass) {
        try {
            // "mask" is common to all reports and handled here, the plug-in's class does not have to know it
            JsonNode own = raw.deepCopy();
            if (own instanceof ObjectNode object) {
                object.remove("mask");
            }
            return MAPPER.treeToValue(own, configClass);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new DsatException("Report '" + type + "' config is not valid: " + e.getMessage());
        }
    }

    private JsonNode resolve(JsonNode node, Function<String, String> environment) {
        if (node.isTextual()) {
            return new TextNode(replace(node.asText(), environment));
        }
        if (node.isObject()) {
            ObjectNode copy = MAPPER.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                copy.set(field.getKey(), resolve(field.getValue(), environment));
            }
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = MAPPER.createArrayNode();
            node.forEach(item -> copy.add(resolve(item, environment)));
            return copy;
        }
        return node;
    }

    private String replace(String text, Function<String, String> environment) {
        Matcher matcher = ENV.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String value = environment.apply(matcher.group(1));
            if (value == null) {
                throw new DsatException("Report '" + type + "': can't resolve " + matcher.group()
                        + ": environment variable '" + matcher.group(1) + "' is not set");
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }

}
