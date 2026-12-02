package com.equbik.framework.perform;

import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.output_models.ActionResult;
import com.equbik.framework.perform.exceptions.StepActionException;
import com.equbik.framework.services.StaticVariables;
import com.equbik.framework.services.dictionaries.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Characterisation of StepActionPerform.preConfigElements, keyed on the action name.
 * Running a step after a Failed one skips every element, so substitution is observable without any driver.
 **/
class StepSubstitutionTest {

    private final Map<String, String> variables = new LinkedHashMap<>();

    @BeforeEach
    @AfterEach
    void clearStatics() {
        StaticVariables.sharedData.clear();
        StaticVariables.ids.clear();
        StaticVariables.isConfigured.clear();
    }

    private static Element element(String action, String marker, String code, String value, String related) {
        return new Element(1, "s", "st", "e", marker, action, code, value, related);
    }

    private Element run(Element element) {
        StepActionPerform step = new StepActionPerform(new StubExecution("selenium"), new Environment(),
                List.of(element), variables, "st");
        step.process(Status.Failed);
        return element;
    }

    @Test
    void valueRuleAppliesToSendKeysThreadSleepUploadFileRobotKeys() {
        variables.put("$V", "resolved");
        for (String action : List.of("SendKeys", "ThreadSleep", "UploadFile", "RobotKeys")) {
            Element e = run(element(action, "m", "c", "$V", ""));
            assertEquals("resolved", e.getValue(), action);
            assertEquals("m", e.getMarker(), action);
        }
    }

    @Test
    void valueRuleLeavesNonVariableValuesAlone() {
        variables.put("$V", "resolved");

        assertEquals("plain", run(element("SendKeys", "m", "c", "plain", "")).getValue());
    }

    @Test
    void markerRuleReplacesTheVariableInsideTheMarker() {
        variables.put("$LINK", "Wiki");
        for (String action : List.of("ClickElement", "GetSimpleText")) {
            Element e = run(element(action, "//a[text()='$LINK']", "", "$LINK", ""));
            assertEquals("//a[text()='Wiki']", e.getMarker(), action);
            assertEquals("$LINK", e.getValue(), action);
        }
    }

    @Test
    void markerRuleNeedsTheValueToNameAVariable() {
        variables.put("$LINK", "Wiki");

        assertEquals("//a[text()='$LINK']", run(element("ClickElement", "//a[text()='$LINK']", "", "", "")).getMarker());
    }

    @Test
    void codeRuleReplacesEveryVariableInTheBodyOfPostAndPut() {
        variables.put("$A", "1");
        variables.put("$B", "2");
        for (String action : List.of("POSTRequest", "PUTRequest")) {
            Element e = run(element(action, "/api/users", "{\"a\":$A,\"b\":$B}", "", "11"));
            assertEquals("{\"a\":1,\"b\":2}", e.getCode(), action);
        }
    }

    @Test
    void codeRuleIsNullSafe() {
        variables.put("$A", "1");

        assertNull(run(element("POSTRequest", "/api/users", null, "", "")).getCode());
    }

    @Test
    void httpMarkerRuleAppendsVariableWhenThereIsNoRelatedElement() {
        variables.put("$ID", "42");
        for (String action : List.of("GETRequest", "PUTRequest", "DELETERequest")) {
            Element e = run(element(action, "/api/users", "", "$ID", null));
            assertEquals("42", e.getValue(), action);
            assertEquals("/api/users/42", e.getMarker(), action);
        }
    }

    @Test
    void httpMarkerRuleLeavesTheMarkerAloneWhenTheVariableIsMissing() {
        // no more "/null" suffix (B5 for this rule)
        Element e = run(element("GETRequest", "/api/users", "", "$MISSING", null));

        assertEquals("$MISSING", e.getValue());
        assertEquals("/api/users", e.getMarker());
    }

    @Test
    void httpMarkerRuleIsSkippedWhenRelatedElementIsSet() {
        variables.put("$ID", "42");

        Element e = run(element("GETRequest", "/api/users", "", "$ID", "11"));

        assertEquals("/api/users", e.getMarker());
        assertEquals("$ID", e.getValue());
    }

    @Test
    void csvEmptyRelatedElementCountsAsSet() {
        // CSV loading gives "" for an empty cell, not null, so the rule does not fire for CSV rows
        variables.put("$ID", "42");

        assertEquals("/api/users", run(element("GETRequest", "/api/users", "", "$ID", "")).getMarker());
    }

    @Test
    void otherActionsAreUntouched() {
        variables.put("$V", "resolved");
        for (String action : List.of("ClickEnter", "SetGlobalHeader", "FocusAndClick", "101", "NoSuchAction")) {
            Element e = run(element(action, "$V", "$V", "$V", null));
            assertEquals("$V", e.getValue(), action);
            assertEquals("$V", e.getMarker(), action);
            assertEquals("$V", e.getCode(), action);
        }
    }

    @Test
    void nullActionNameDoesNotBreakSubstitution() {
        assertDoesNotThrow(() -> run(element(null, "m", "c", "v", null)));
    }

    @Test
    void afterAFailedStepEveryElementIsSkipped() {
        StepActionPerform step = new StepActionPerform(new StubExecution("selenium"), new Environment(),
                List.of(element("SendKeys", "m", "", "v", ""), element("ClickElement", "m", "", "", "")), variables, "st");

        step.process(Status.Failed);

        List<ActionResult> results = step.getStepResult().getActionResultsList();
        assertEquals(2, results.size());
        assertTrue(results.stream().allMatch(r -> r.getStatus() == Status.Skipped));
        assertEquals("st", step.getStepResult().getStepName());
    }

    @Test
    void stepWithoutElementsIsAStepActionException() {
        StepActionPerform step = new StepActionPerform(new StubExecution("selenium"), new Environment(), List.of(),
                variables, "st");

        assertThrows(StepActionException.class, () -> step.process(Status.Success));
    }

}
