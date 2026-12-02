package com.equbik.framework.perform;

import com.equbik.framework.executions.Execution;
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
 * Characterisation of StepActionPerform.preConfigElements, keyed on the numeric action codes.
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

    private static Element element(int code, String marker, String codeField, String value, String related) {
        return new Element(1, "s", "st", "e", marker, new Element.Action(StaticVariables.action(code), code), codeField, value, related);
    }

    private Element run(Element element) {
        StepActionPerform step = new StepActionPerform(new Execution() {
        }, new Environment(), List.of(element), variables, "st");
        step.process(Status.Failed);
        return element;
    }

    @Test
    void valueRuleAppliesToSendKeysThreadSleepUploadFileRobotKeys() {
        variables.put("$V", "resolved");
        for (int code : new int[]{2, 8, 13, 25}) {
            Element e = run(element(code, "m", "c", "$V", ""));
            assertEquals("resolved", e.getValue(), "code " + code);
            assertEquals("m", e.getMarker(), "code " + code);
        }
    }

    @Test
    void valueRuleLeavesNonVariableValuesAlone() {
        variables.put("$V", "resolved");

        assertEquals("plain", run(element(2, "m", "c", "plain", "")).getValue());
    }

    @Test
    void markerRuleReplacesTheVariableInsideTheMarker() {
        variables.put("$LINK", "Wiki");
        for (int code : new int[]{7, 12}) {
            Element e = run(element(code, "//a[text()='$LINK']", "", "$LINK", ""));
            assertEquals("//a[text()='Wiki']", e.getMarker(), "code " + code);
            assertEquals("$LINK", e.getValue(), "code " + code);
        }
    }

    @Test
    void clickAndTextCodesWithoutMarkerRuleAreUntouched() {
        variables.put("$LINK", "Wiki");
        for (int code : new int[]{1, 3}) {
            Element e = run(element(code, "//a[text()='$LINK']", "", "$LINK", ""));
            assertEquals("//a[text()='$LINK']", e.getMarker(), "code " + code);
        }
    }

    @Test
    void codeRuleReplacesEveryVariableInCode() {
        variables.put("$A", "1");
        variables.put("$B", "2");

        Element e = run(element(19, "m", "{\"a\":$A,\"b\":$B}", "", ""));

        assertEquals("{\"a\":1,\"b\":2}", e.getCode());
    }

    @Test
    void httpMarkerRuleAppendsVariableWhenThereIsNoRelatedElement() {
        variables.put("$ID", "42");
        for (int code : new int[]{20, 22}) {
            Element e = run(element(code, "/api/users", "", "$ID", null));
            assertEquals("42", e.getValue(), "code " + code);
            assertEquals("/api/users/42", e.getMarker(), "code " + code);
        }
    }

    @Test
    void httpMarkerRuleWithMissingVariableAppendsLiteralNull() {
        // known bug B5, pinned
        Element e = run(element(20, "/api/users", "", "$MISSING", null));

        assertNull(e.getValue());
        assertEquals("/api/users/null", e.getMarker());
    }

    @Test
    void httpMarkerRuleIsSkippedWhenRelatedElementIsSet() {
        variables.put("$ID", "42");

        Element e = run(element(20, "/api/users", "", "$ID", "11"));

        assertEquals("/api/users", e.getMarker());
        assertEquals("$ID", e.getValue());
    }

    @Test
    void code21AppliesHttpMarkerAndCodeRules() {
        variables.put("$ID", "42");
        variables.put("$N", "emil");

        Element e = run(element(21, "/api/users", "{\"n\":\"$N\"}", "$ID", null));

        assertEquals("/api/users/42", e.getMarker());
        assertEquals("{\"n\":\"emil\"}", e.getCode());
    }

    @Test
    void globalTokenRuleReadsSharedDataByRelatedElement() {
        StaticVariables.sharedData.put("token-key", "secret");

        assertEquals("secret", run(element(24, "m", "", "x", "token-key")).getValue());
    }

    @Test
    void globalTokenRuleWithoutRelatedElementClearsValue() {
        assertEquals("", run(element(24, "m", "", "x", null)).getValue());
    }

    @Test
    void workingRestCodesGetNoSubstitution() {
        // known bug B1, pinned: the rules above are keyed on codes 19-24 but REST codes are 118-124
        variables.put("$ID", "42");
        variables.put("$N", "emil");
        for (int code : new int[]{118, 119, 120, 121, 122, 124}) {
            Element e = run(element(code, "/api/users", "{\"n\":\"$N\"}", "$ID", null));
            assertEquals("/api/users", e.getMarker(), "code " + code);
            assertEquals("{\"n\":\"$N\"}", e.getCode(), "code " + code);
            assertEquals("$ID", e.getValue(), "code " + code);
        }
    }

    @Test
    void afterAFailedStepEveryElementIsSkipped() {
        StepActionPerform step = new StepActionPerform(new Execution() {
        }, new Environment(),
                List.of(element(2, "m", "", "v", ""), element(1, "m", "", "", "")), variables, "st");

        step.process(Status.Failed);

        List<ActionResult> results = step.getStepResult().getActionResultsList();
        assertEquals(2, results.size());
        assertTrue(results.stream().allMatch(r -> r.getStatus() == Status.Skipped));
        assertEquals("st", step.getStepResult().getStepName());
    }

    @Test
    void stepWithoutElementsIsAStepActionException() {
        StepActionPerform step = new StepActionPerform(new Execution() {
        }, new Environment(), List.of(), variables, "st");

        assertThrows(StepActionException.class, () -> step.process(Status.Success));
    }

}
