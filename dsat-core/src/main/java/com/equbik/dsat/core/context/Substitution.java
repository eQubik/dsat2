package com.equbik.dsat.core.context;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.ElementData;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.core.perform.exceptions.ElementActionException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class Substitution {

    /*
     * Substitution class resolves placeholders in the marker, value, code and attribute values of a COPY of an element:
     *   $NAME            a step variable, by its declared key (an undeclared name stays as it is)
     *   ${env:NAME}      an environment variable
     *   ${ref:10.id}     an output stored by element 10 in the scenario context (see ElementData)
     * The result of a replacement is never scanned again. An unresolvable ${env:...} or ${ref:...} fails
     * with the scenario, step and element named
     */

    private static final String EXPLICIT = "\\$\\{(env|ref):([^}]*)\\}";

    private final Map<String, String> variables;
    private final ScenarioContext context;
    private final Function<String, String> environment;
    private final Pattern pattern;

    public Substitution(Map<String, String> variables, ScenarioContext context) {
        this(variables, context, System::getenv);
    }

    public Substitution(Map<String, String> variables, ScenarioContext context, Function<String, String> environment) {
        this.variables = variables == null ? Map.of() : variables;
        this.context = context;
        this.environment = Objects.requireNonNull(environment, "environment");
        this.pattern = pattern(this.variables);
    }

    /**
     * One ${env:NAME} or ${ref:...} written in an element: the kind ("env" or "ref"), what follows the colon, and the
     * placeholder as written.
     **/
    public record Placeholder(String kind, String name, String text) {
    }

    /**
     * The explicit placeholders in the marker, value, code and attribute values of a template, in that order. What
     * apply(...) would have to resolve, so the planner can check it before the run.
     **/
    public static List<Placeholder> placeholders(Element template) {
        List<String> texts = new ArrayList<>(List.of(
                Objects.toString(template.getMarker(), ""), Objects.toString(template.getValue(), ""),
                Objects.toString(template.getCode(), "")));
        if (template.getAttributes() != null) {
            template.getAttributes().values().forEach(value -> texts.add(Objects.toString(value, "")));
        }
        Pattern explicit = Pattern.compile(EXPLICIT);
        List<Placeholder> found = new ArrayList<>();
        for (String text : texts) {
            Matcher matcher = explicit.matcher(text);
            while (matcher.find()) {
                found.add(new Placeholder(matcher.group(1), matcher.group(2), matcher.group()));
            }
        }
        return found;
    }

    public Element apply(Element template) {
        Element copy = template.copy();
        copy.setMarker(replace(copy.getMarker(), template));
        copy.setValue(replace(copy.getValue(), template));
        copy.setCode(replace(copy.getCode(), template));
        Map<String, String> attributes = new LinkedHashMap<>();
        if (copy.getAttributes() != null) {
            copy.getAttributes().forEach((name, value) -> attributes.put(name, replace(value, template)));
        }
        copy.setAttributes(attributes);
        return copy;
    }

    private String replace(String text, Element element) {
        if (text == null) {
            return null;
        }
        Matcher matcher = pattern.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String replacement = matcher.group(1) == null
                    ? variables.getOrDefault(matcher.group(), matcher.group())
                    : explicit(matcher.group(1), matcher.group(2), matcher.group(), element);
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private String explicit(String kind, String name, String placeholder, Element element) {
        if (kind.equals("env")) {
            String value = environment.apply(name);
            if (value == null) {
                throw failure(element, placeholder, "environment variable '" + name + "' is not set");
            }
            SecretMasker.of(context).register(value);
            return value;
        }
        int dot = name.indexOf('.');
        if (dot <= 0 || dot == name.length() - 1) {
            throw failure(element, placeholder, "expected ${ref:<element id>.<field>}");
        }
        String id = name.substring(0, dot);
        String field = name.substring(dot + 1);
        Object stored = context == null ? null : context.get(ElementData.key(id, field), Object.class).orElse(null);
        if (stored == null) {
            throw failure(element, placeholder, "element " + id + " has not stored '" + field
                    + "' (it has to run earlier in the same scenario)");
        }
        return String.valueOf(stored);
    }

    private static ElementActionException failure(Element element, String placeholder, String reason) {
        return new ElementActionException("scenario " + element.getScenario() + ", step " + element.getStep()
                + ", element " + element.getName() + " (id " + element.getId() + "): can't resolve "
                + placeholder + ": " + reason);
    }

    private static Pattern pattern(Map<String, String> variables) {
        // Longest key first, so that $AB is not cut short by $A
        String keys = variables.keySet().stream()
                .filter(key -> key != null && !key.isEmpty())
                .sorted(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()))
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
        return Pattern.compile(keys.isEmpty() ? EXPLICIT : EXPLICIT + "|" + keys);
    }

}
