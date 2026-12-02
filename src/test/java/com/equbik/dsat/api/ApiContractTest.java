package com.equbik.dsat.api;

import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.services.dictionaries.Status;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ApiContractTest {

    @DsatAction(executor = "demo", name = "Hello")
    static class Hello implements Action {
        @Override
        public ActionResult execute(ActionContext context) {
            return ActionResult.success();
        }
    }

    @Test
    void successHasNoMessageDetailsOrAttachments() {
        ActionResult result = ActionResult.success();

        assertEquals(Status.Success, result.status());
        assertEquals("", result.message());
        assertTrue(result.details().isEmpty());
        assertTrue(result.attachments().isEmpty());
    }

    @Test
    void failedCarriesTheMessage() {
        ActionResult result = ActionResult.failed("boom");

        assertEquals(Status.Failed, result.status());
        assertEquals("boom", result.message());
    }

    @Test
    void ofCopiesDetailsInOrderAndTheyAreReadOnly() {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("b", "1");
        details.put("a", "2");

        ActionResult result = ActionResult.of(Status.Skipped, null, details);
        details.put("c", "3");

        assertEquals(Status.Skipped, result.status());
        assertEquals("", result.message());
        assertEquals(List.of("b", "a"), List.copyOf(result.details().keySet()));
        assertThrows(UnsupportedOperationException.class, () -> result.details().put("x", "y"));
    }

    @Test
    void elementAttributesDefaultToEmptyAndAreReadByName() {
        Element element = new Element(1, "s", "st", "e", "m", new Element.Action("ClickElement", 1), "", "", "");

        assertTrue(element.getAttributes().isEmpty());
        assertEquals(java.util.Optional.empty(), element.attribute("timeout"));

        element.getAttributes().put("timeout", "5");

        assertEquals("5", element.attribute("timeout").orElseThrow());
    }

    @Test
    void noArgElementAlsoHasEmptyAttributes() {
        assertTrue(new Element().getAttributes().isEmpty());
        assertTrue(new Element().attribute("x").isEmpty());
    }

    @Test
    void dsatActionIsReadableAtRuntimeWithoutInstantiating() {
        DsatAction meta = Hello.class.getAnnotation(DsatAction.class);

        assertEquals("demo", meta.executor());
        assertEquals("Hello", meta.name());
    }

    @Test
    void sessionSnapshotDefaultsToEmpty() {
        ExecutorSession session = new ExecutorSession() {
            @Override
            public String type() {
                return "demo";
            }

            @Override
            public void close() {
            }
        };

        assertTrue(session.snapshot().isEmpty());
    }

}
