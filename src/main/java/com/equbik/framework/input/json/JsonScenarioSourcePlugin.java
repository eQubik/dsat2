package com.equbik.framework.input.json;

import com.equbik.dsat.api.ElementRef;
import com.equbik.dsat.api.ExecutorRef;
import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.InputRef;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.ScenarioSourcePlugin;
import com.equbik.dsat.api.SourceInfo;
import com.equbik.dsat.api.StepDefinition;
import com.equbik.dsat.api.StepItem;
import com.equbik.framework.models.element_model.Element;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class JsonScenarioSourcePlugin implements ScenarioSourcePlugin {

    /*
     * JsonScenarioSourcePlugin class is the built-in scenario source of the "json" type: one file is one scenario.
     * A step item is either a name (a reference) or an object (an inline element). Unknown properties fail,
     * as they always did. Messages do not name the file, the caller adds it
     */

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> SCENARIO_FIELDS =
            Set.of("name", "description", "executor", "elements", "steps", "variables", "depends_on", "tags");
    private static final Set<String> EXECUTOR_FIELDS = Set.of("name", "remote");
    private static final Set<String> STEP_FIELDS = Set.of("step_name", "name", "elements", "variables");
    private static final Set<String> ELEMENT_FIELDS =
            Set.of("id", "name", "action", "marker", "code", "value", "related_element", "attributes");

    @Override
    public String type() {
        return "json";
    }

    @Override
    public boolean supports(InputRef input) {
        return "json".equalsIgnoreCase(input.type())
                || (input.location() != null && input.location().toLowerCase(Locale.ROOT).endsWith(".json"));
    }

    @Override
    public List<ScenarioDefinition> load(InputRef input) {
        try (JsonParser parser = MAPPER.createParser(Path.of(input.location()).toFile())) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw new IllegalArgumentException("a scenario must be a JSON object");
            }
            int line = parser.currentTokenLocation().getLineNr();
            JsonNode root = MAPPER.readTree(parser);
            return List.of(scenario(root, new SourceInfo(input.location(), line)));
        } catch (IOException e) {
            throw new IllegalArgumentException("can't read the scenario: " + e.getMessage(), e);
        }
    }

    private ScenarioDefinition scenario(JsonNode root, SourceInfo origin) {
        String name = scalar(root, "name", "scenario");
        String where = name == null ? "scenario" : "scenario '" + name + "'";
        checkFields(root, SCENARIO_FIELDS, where);
        List<InlineElement> elements = new ArrayList<>();
        for (JsonNode node : array(root, "elements", where)) {
            elements.add(inline(node, where, name, null));
        }
        List<StepDefinition> steps = new ArrayList<>();
        for (JsonNode node : array(root, "steps", where)) {
            steps.add(step(node, where, name));
        }
        return new ScenarioDefinition(name, scalar(root, "description", where), executor(root, where), elements, steps,
                stringMap(root, "variables", where), strings(root, "depends_on", where),
                new LinkedHashSet<>(strings(root, "tags", where)), origin);
    }

    private ExecutorRef executor(JsonNode root, String where) {
        JsonNode node = root.get("executor");
        if (node == null || node.isNull()) {
            return new ExecutorRef(null);
        }
        checkFields(node, EXECUTOR_FIELDS, where + ": executor");
        if (node.has("remote")) {
            throw new IllegalArgumentException(where + ": executor.remote is not supported, name an executor entry of "
                    + "the environment file instead (\"executor\": {\"name\": \"<key>\"})");
        }
        return new ExecutorRef(scalar(node, "name", where + ": executor"));
    }

    private StepDefinition step(JsonNode node, String scenarioWhere, String scenarioName) {
        checkFields(node, STEP_FIELDS, scenarioWhere + ": a step");
        if (node.has("step_name") && node.has("name")) {
            throw new IllegalArgumentException(scenarioWhere + ": a step has both step_name and name");
        }
        String name = scalar(node, node.has("step_name") ? "step_name" : "name", scenarioWhere + ": a step");
        String where = scenarioWhere + ", step" + (name == null ? "" : " '" + name + "'");
        List<StepItem> items = new ArrayList<>();
        for (JsonNode item : array(node, "elements", where)) {
            if (item.isTextual()) {
                items.add(new ElementRef(item.asText()));
            } else if (item.isObject()) {
                items.add(inline(item, where, scenarioName, name));
            } else {
                throw new IllegalArgumentException(where + ": an element is a name or an object");
            }
        }
        return new StepDefinition(name, items, stringMap(node, "variables", where));
    }

    private InlineElement inline(JsonNode node, String where, String scenario, String step) {
        checkFields(node, ELEMENT_FIELDS, where + ": an inline element");
        String name = scalar(node, "name", where);
        String context = where + ", element" + (name == null ? "" : " '" + name + "'");
        Integer id = null;
        if (node.hasNonNull("id")) {
            JsonNode idNode = node.get("id");
            if (!idNode.isIntegralNumber() || !idNode.canConvertToInt()) {
                throw new IllegalArgumentException(context + ": id must be an integer");
            }
            id = idNode.asInt();
        }
        Element element = new Element(id, scenario, step, name,
                orEmpty(scalar(node, "marker", context)), scalar(node, "action", context),
                orEmpty(scalar(node, "code", context)), orEmpty(scalar(node, "value", context)),
                scalar(node, "related_element", context), stringMap(node, "attributes", context));
        return new InlineElement(element);
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }

    private static Map<String, String> stringMap(JsonNode node, String field, String where) {
        Map<String, String> result = new LinkedHashMap<>();
        JsonNode map = node.get(field);
        if (map == null || map.isNull()) {
            return result;
        }
        if (!map.isObject()) {
            throw new IllegalArgumentException(where + ": " + field + " must be an object");
        }
        Iterator<Map.Entry<String, JsonNode>> entries = map.fields();
        while (entries.hasNext()) {
            Map.Entry<String, JsonNode> entry = entries.next();
            if (entry.getValue().isContainerNode()) {
                throw new IllegalArgumentException(where + ": " + field + " '" + entry.getKey() + "' must be text");
            }
            result.put(entry.getKey(), entry.getValue().isNull() ? "" : entry.getValue().asText());
        }
        return result;
    }

    private static List<String> strings(JsonNode node, String field, String where) {
        List<String> result = new ArrayList<>();
        for (JsonNode item : array(node, field, where)) {
            if (!item.isValueNode() || item.isNull()) {
                throw new IllegalArgumentException(where + ": " + field + " holds text only");
            }
            result.add(item.asText());
        }
        return result;
    }

    private static Iterable<JsonNode> array(JsonNode node, String field, String where) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return List.of();
        }
        if (!value.isArray()) {
            throw new IllegalArgumentException(where + ": " + field + " must be an array");
        }
        return value;
    }

    private static String scalar(JsonNode node, String field, String where) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isValueNode()) {
            throw new IllegalArgumentException(where + ": " + field + " must be text");
        }
        return value.asText();
    }

    private static void checkFields(JsonNode node, Set<String> allowed, String where) {
        if (!node.isObject()) {
            throw new IllegalArgumentException(where + " must be an object");
        }
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!allowed.contains(name)) {
                throw new IllegalArgumentException(where + ": unknown property '" + name + "'. Known: "
                        + new TreeSet<>(allowed));
            }
        }
    }

}
