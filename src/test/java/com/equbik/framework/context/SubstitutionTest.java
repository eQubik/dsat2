package com.equbik.framework.context;

import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.perform.exceptions.ElementActionException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SubstitutionTest {

    private final Map<String, String> variables = new LinkedHashMap<>();
    private final DefaultScenarioContext context = new DefaultScenarioContext(new DefaultSuiteContext());
    private final Map<String, String> environment = new LinkedHashMap<>();

    private Element apply(Element element) {
        return new Substitution(variables, context, environment::get).apply(element);
    }

    private static Element element(String marker, String code, String value) {
        return new Element(7, "scn", "st", "el", marker, "Any", code, value, "");
    }

    @Test
    void replacesVariablesInMarkerValueCodeAndAttributes() {
        variables.put("$A", "1");
        Element template = element("/x/$A", "{\"a\":$A}", "$A");
        template.getAttributes().put("k", "v$A");

        Element copy = apply(template);

        assertEquals("/x/1", copy.getMarker());
        assertEquals("{\"a\":1}", copy.getCode());
        assertEquals("1", copy.getValue());
        assertEquals("v1", copy.getAttributes().get("k"));
    }

    @Test
    void theTemplateIsNeverMutated() {
        variables.put("$A", "1");
        Element template = element("$A", "$A", "$A");
        template.getAttributes().put("k", "$A");

        apply(template);

        assertEquals("$A", template.getMarker());
        assertEquals("$A", template.getCode());
        assertEquals("$A", template.getValue());
        assertEquals("$A", template.getAttributes().get("k"));
    }

    @Test
    void theLongestKeyWins() {
        variables.put("$A", "short");
        variables.put("$AB", "long");

        assertEquals("long short", apply(element("m", "c", "$AB $A")).getValue());
    }

    @Test
    void aReplacementIsNotScannedAgain() {
        variables.put("$A", "$B");
        variables.put("$B", "boom");

        assertEquals("$B", apply(element("m", "c", "$A")).getValue());
    }

    @Test
    void anUndeclaredNameStaysLiteral() {
        variables.put("$A", "1");

        assertEquals("$UNKNOWN 1", apply(element("m", "c", "$UNKNOWN $A")).getValue());
    }

    @Test
    void replacementTextWithRegexSpecialsIsTakenLiterally() {
        variables.put("$A", "a\\1$b");

        assertEquals("a\\1$b", apply(element("m", "c", "$A")).getValue());
    }

    @Test
    void environmentVariablesAreResolvedThroughTheLookup() {
        environment.put("HOME_URL", "http://host");

        assertEquals("http://host/x", apply(element("${env:HOME_URL}/x", "c", "v")).getMarker());
    }

    @Test
    void anUnsetEnvironmentVariableFailsWithTheElementNamed() {
        ElementActionException e = assertThrows(ElementActionException.class,
                () -> apply(element("${env:NOPE}", "c", "v")));

        assertEquals("scenario scn, step st, element el (id 7): can't resolve ${env:NOPE}: "
                + "environment variable 'NOPE' is not set", e.getMessage());
    }

    @Test
    void outputsOfEarlierElementsAreResolvedByReference() {
        context.put("element.11.id", 42);
        context.put("element.12.value", "tok");

        Element copy = apply(element("/u/${ref:11.id}", "c", "${ref:12.value}"));

        assertEquals("/u/42", copy.getMarker());
        assertEquals("tok", copy.getValue());
    }

    @Test
    void aReferenceToAnOutputThatIsNotThereFails() {
        ElementActionException e = assertThrows(ElementActionException.class,
                () -> apply(element("m", "c", "${ref:11.id}")));

        assertTrue(e.getMessage().startsWith("scenario scn, step st, element el (id 7): can't resolve ${ref:11.id}"),
                e.getMessage());
    }

    @Test
    void aMalformedReferenceFails() {
        assertThrows(ElementActionException.class, () -> apply(element("m", "c", "${ref:nodot}")));
        assertThrows(ElementActionException.class, () -> apply(element("m", "c", "${ref:.id}")));
        assertThrows(ElementActionException.class, () -> apply(element("m", "c", "${ref:11.}")));
    }

    @Test
    void nullFieldsAndNullVariablesAreTolerated() {
        Element template = element(null, null, null);
        template.setAttributes(null);

        Element copy = new Substitution(null, context, environment::get).apply(template);

        assertNull(copy.getMarker());
        assertNull(copy.getCode());
        assertNull(copy.getValue());
        assertTrue(copy.getAttributes().isEmpty());
    }

}
