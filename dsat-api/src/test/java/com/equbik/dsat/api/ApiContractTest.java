package com.equbik.dsat.api;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.Status;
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
        Element element = new Element(1, "s", "st", "e", "m", "ClickElement", "", "", "");

        assertTrue(element.getAttributes().isEmpty());
        assertEquals(java.util.Optional.empty(), element.attribute("timeout"));

        element.getAttributes().put("timeout", "5");

        assertEquals("5", element.attribute("timeout").orElseThrow());
    }

    @Test
    void attributesFormatParsesPairsAndRejectsBadOnes() {
        Map<String, String> parsed = AttributesFormat.parse(" key = a=b c ;;other=");

        assertEquals(" a=b c ", parsed.get("key"));
        assertEquals("", parsed.get("other"));
        assertTrue(AttributesFormat.parse(null).isEmpty());
        assertTrue(AttributesFormat.parse("").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> AttributesFormat.parse("justtext"));
        assertThrows(IllegalArgumentException.class, () -> AttributesFormat.parse("=v"));
        assertThrows(IllegalArgumentException.class, () -> AttributesFormat.parse("k=1;k=2"));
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
    void aPluginCanRegisterAnElementSource() {
        List<String> registered = new java.util.ArrayList<>();
        PluginRegistry registry = new PluginRegistry() {
            @Override
            public void executor(ExecutorPlugin executor) {
            }

            @Override
            public void elementSource(ElementSourcePlugin source) {
                registered.add(source.type());
            }

            @Override
            public void scenarioSource(ScenarioSourcePlugin source) {
            }

            @Override
            public void reporter(ReporterPlugin reporter) {
            }

            @Override
            public void actions(ActionProvider provider) {
            }
        };
        DsatPlugin plugin = new DsatPlugin() {
            @Override
            public String id() {
                return "demo";
            }

            @Override
            public void register(PluginRegistry r) {
                r.elementSource(new ElementSourcePlugin() {
                    @Override
                    public String type() {
                        return "demo-source";
                    }

                    @Override
                    public ElementSource open(SourceConfig config) {
                        return List::of;
                    }
                });
            }
        };

        plugin.register(registry);

        assertEquals(List.of("demo-source"), registered);
    }

    @Test
    void elementSourceCloseDefaultsToNoOp() {
        ElementSource source = List::of;

        assertDoesNotThrow(source::close);
        assertTrue(source.load().isEmpty());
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
