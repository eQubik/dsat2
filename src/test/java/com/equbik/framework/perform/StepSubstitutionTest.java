package com.equbik.framework.perform;

import com.equbik.dsat.api.ActionResult;
import com.equbik.framework.actions.ActionRegistry;
import com.equbik.framework.context.DefaultScenarioContext;
import com.equbik.framework.context.DefaultSuiteContext;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.perform.exceptions.ElementActionException;
import com.equbik.framework.perform.exceptions.StepActionException;
import com.equbik.framework.services.dictionaries.Status;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Substitution through the whole step -> element -> action path. A recording action sees exactly what a real
 * action would be given, so no driver and no server are needed.
 **/
class StepSubstitutionTest {

    private final Map<String, String> variables = new LinkedHashMap<>();
    private final DefaultScenarioContext context = new DefaultScenarioContext(new DefaultSuiteContext());
    private final List<Element> seen = new ArrayList<>();
    private final ActionRegistry registry = recordingRegistry();

    private ActionRegistry recordingRegistry() {
        ActionRegistry result = new ActionRegistry();
        for (String name : List.of("SendKeys", "GETRequest", "AnythingAtAll", "101")) {
            result.register("rec", name, () -> action -> {
                seen.add(action.element());
                return ActionResult.success();
            }, "test");
        }
        return result;
    }

    private static Element element(String action, String marker, String code, String value) {
        return new Element(1, "scn", "st", "e", marker, action, code, value, "");
    }

    private com.equbik.framework.models.output_models.ActionResult perform(Element element, Status previous) {
        return new ElementActionPerform(new StubExecution("rec"), element, variables, previous, context, registry)
                .getAction();
    }

    @Test
    void everyActionGetsTheSameGenericSubstitution() {
        variables.put("$V", "resolved");
        for (String action : List.of("SendKeys", "GETRequest", "AnythingAtAll", "101")) {
            Element template = element(action, "//a[text()='$V']", "{\"a\":\"$V\"}", "$V");
            template.getAttributes().put("name", "$V");

            perform(template, Status.Success);

            Element given = seen.get(seen.size() - 1);
            assertEquals("//a[text()='resolved']", given.getMarker(), action);
            assertEquals("{\"a\":\"resolved\"}", given.getCode(), action);
            assertEquals("resolved", given.getValue(), action);
            assertEquals("resolved", given.getAttributes().get("name"), action);
        }
    }

    @Test
    void theActionGetsACopyAndTheTemplateStaysUntouched() {
        variables.put("$V", "resolved");
        Element template = element("SendKeys", "m", "c", "$V");

        perform(template, Status.Success);
        perform(template, Status.Success);

        assertEquals("$V", template.getValue());
        assertNotSame(template, seen.get(0));
        assertNotSame(seen.get(0), seen.get(1));
        assertEquals("resolved", seen.get(1).getValue());
    }

    @Test
    void anUndeclaredVariableStaysLiteral() {
        variables.put("$V", "resolved");

        perform(element("SendKeys", "m", "c", "$OTHER and $V"), Status.Success);

        assertEquals("$OTHER and resolved", seen.get(0).getValue());
    }

    @Test
    void aStoredOutputIsReachableByReference() {
        context.put("element.11.id", 42);
        context.put("element.12.value", "token");

        perform(element("SendKeys", "/users/${ref:11.id}", "c", "${ref:12.value}"), Status.Success);

        assertEquals("/users/42", seen.get(0).getMarker());
        assertEquals("token", seen.get(0).getValue());
    }

    @Test
    void anUnresolvedReferenceFailsAndNamesScenarioStepAndElement() {
        ElementActionException e = assertThrows(ElementActionException.class,
                () -> perform(element("SendKeys", "m", "c", "${ref:11.id}"), Status.Success));

        assertTrue(e.getMessage().contains("scenario scn, step st, element e (id 1)"), e.getMessage());
        assertTrue(e.getMessage().contains("${ref:11.id}"), e.getMessage());
        assertTrue(seen.isEmpty());
    }

    @Test
    void skippedElementsAreNotSubstituted() {
        variables.put("$V", "resolved");
        Element template = element("SendKeys", "m", "c", "${ref:11.id} $V");

        com.equbik.framework.models.output_models.ActionResult result = perform(template, Status.Failed);

        assertEquals(Status.Skipped, result.getStatus());
        assertTrue(seen.isEmpty());
        assertEquals("${ref:11.id} $V", template.getValue());
    }

    @Test
    void afterAFailedStepEveryElementIsSkipped() {
        StepActionPerform step = new StepActionPerform(new StubExecution("rec"),
                List.of(element("SendKeys", "m", "", "v"), element("GETRequest", "m", "", "")), variables, "st",
                context);

        step.process(Status.Failed);

        List<com.equbik.framework.models.output_models.ActionResult> results = step.getStepResult().getActionResultsList();
        assertEquals(2, results.size());
        assertTrue(results.stream().allMatch(r -> r.getStatus() == Status.Skipped));
        assertEquals("st", step.getStepResult().getStepName());
    }

    @Test
    void stepActionPerformKnowsNoActionNames() throws java.io.IOException {
        String source = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/equbik/framework/perform/StepActionPerform.java"));

        assertFalse(source.contains("getActionType"));
        assertFalse(source.contains("\"SendKeys\""));
        assertFalse(source.contains("Request\""));
    }

    @Test
    void stepWithoutElementsIsAStepActionException() {
        StepActionPerform step = new StepActionPerform(new StubExecution("rec"), List.of(), variables, "st", context);

        assertThrows(StepActionException.class, () -> step.process(Status.Success));
    }

}
