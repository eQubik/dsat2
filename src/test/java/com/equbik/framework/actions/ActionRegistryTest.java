package com.equbik.framework.actions;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ActionProvider;
import com.equbik.dsat.api.ActionResult;
import com.equbik.dsat.api.DsatAction;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.context.DefaultScenarioContext;
import com.equbik.framework.context.DefaultSuiteContext;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.perform.ElementActionPerform;
import com.equbik.framework.perform.StubExecution;
import com.equbik.framework.perform.exceptions.ElementActionException;
import com.equbik.framework.services.dictionaries.Status;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class ActionRegistryTest {

    private static final List<String> REST = List.of("DELETERequest", "GETRequest", "POSTRequest", "PUTRequest", "SetGlobalHeader");

    @DsatAction(executor = "demo", name = "Hello")
    public static class Hello implements Action {
        @Override
        public ActionResult execute(ActionContext context) {
            return ActionResult.success();
        }
    }

    public static class NotAnnotated implements Action {
        @Override
        public ActionResult execute(ActionContext context) {
            return ActionResult.success();
        }
    }

    private static ActionProvider provider(String executor, String... names) {
        return new ActionProvider() {
            @Override
            public String executorType() {
                return executor;
            }

            @Override
            public Map<String, Supplier<Action>> actions() {
                Map<String, Supplier<Action>> map = new LinkedHashMap<>();
                for (String name : names) {
                    map.put(name, () -> ctx -> ActionResult.success());
                }
                return map;
            }
        };
    }

    private static Element element(String action) {
        return new Element(7, "scn", "stp", "el", "m", action, "", "", "");
    }

    @Test
    void builtInKnowsEverySeleniumAndRestActionByName() {
        ActionRegistry registry = ActionRegistry.builtIn();

        assertEquals(19, registry.names("selenium").size(), registry.names("selenium").toString());
        for (String name : List.of("ClickElement", "SendKeys", "GetSimpleText", "ThreadSleep", "UploadFile", "RobotKeys", "JSExecutor")) {
            assertTrue(registry.find("selenium", name).isPresent(), name);
        }
        assertEquals(REST, registry.names("restassured"));
    }

    @Test
    void duplicateExecutorAndNameFromTwoSourcesIsAnError() {
        ActionRegistry registry = new ActionRegistry();
        registry.register(provider("demo", "A"));

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> registry.register("demo", "A", () -> ctx -> ActionResult.success(), "other"));

        assertTrue(e.getMessage().contains("duplicate action demo:A"), e.getMessage());
    }

    @Test
    void sameNameOnDifferentExecutorsIsFine() {
        ActionRegistry registry = new ActionRegistry();
        registry.register(provider("one", "A"));
        registry.register(provider("two", "A"));

        assertTrue(registry.find("one", "A").isPresent());
        assertTrue(registry.find("two", "A").isPresent());
    }

    @Test
    void registeringTheSameSourceTwiceIsANoOp() {
        ActionRegistry registry = new ActionRegistry();
        registry.register(Hello.class);

        assertDoesNotThrow(() -> registry.register(Hello.class));
        assertEquals(List.of("Hello"), registry.names("demo"));
    }

    @Test
    void annotatedClassIsRegisteredByItsAnnotation() {
        ActionRegistry registry = new ActionRegistry();
        registry.register(Hello.class);

        Action action = registry.find("demo", "Hello").orElseThrow().factory().get();

        assertInstanceOf(Hello.class, action);
    }

    @Test
    void classWithoutAnnotationIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ActionRegistry().register(NotAnnotated.class));
    }

    @Test
    void unknownMessageListsKnownNames() {
        ActionRegistry registry = new ActionRegistry();
        registry.register(provider("demo", "B", "A"));

        assertEquals("unknown action 'X' for executor 'demo'. Known: A, B", registry.describeUnknown("demo", "X"));
    }

    @Test
    void unknownMessageHintsAtNumericCodes() {
        String message = ActionRegistry.builtIn().describeUnknown("selenium", "12");

        assertTrue(message.contains("unknown action '12' for executor 'selenium'"), message);
        assertTrue(message.contains("Numeric action codes are not supported"), message);
    }

    @Test
    void unknownMessageHintsAtTheExecutorThatHasTheName() {
        String message = ActionRegistry.builtIn().describeUnknown("selenium", "GETRequest");

        assertTrue(message.contains("exists for executor 'restassured'"), message);
    }

    private static ScenarioContext context() {
        return new DefaultScenarioContext(new DefaultSuiteContext());
    }

    @Test
    void unknownActionFailsWithScenarioStepAndElementInTheMessage() {
        ElementActionPerform perform = new ElementActionPerform(new StubExecution("restassured"),
                element("12"), Map.of(), Status.Success, context());

        ElementActionException e = assertThrows(ElementActionException.class, perform::getAction);

        assertTrue(e.getMessage().contains("scenario scn, step stp, element el (id 7)"), e.getMessage());
        assertTrue(e.getMessage().contains("unknown action '12' for executor 'restassured'"), e.getMessage());
    }

    @Test
    void skippedElementIsNotResolved() {
        ElementActionPerform perform = new ElementActionPerform(new StubExecution("restassured"),
                element("NoSuchAction"), Map.of(), Status.Failed, context());

        assertEquals(Status.Skipped, perform.getAction().getStatus());
    }

    @Test
    void registeredActionIsExecutedWithItsContext() {
        ActionRegistry registry = new ActionRegistry();
        registry.register("restassured", "Echo", () -> ctx -> ActionResult.of(Status.Success, ctx.element().getName(),
                Map.of("var", ctx.variables().get("$V"))), "test");
        ElementActionPerform perform = new ElementActionPerform(new StubExecution("restassured"),
                element("Echo"), Map.of("$V", "x"), Status.Success, context(), registry);

        com.equbik.framework.models.output_models.ActionResult result = perform.getAction();

        assertEquals(Status.Success, result.getStatus());
        assertEquals("el", result.getExecutionContent().get("actionInfo"));
        assertEquals("x", result.getExecutionContent().get("var"));
    }

    @Test
    void elementActionPerformHasNoReflectiveLookupOrInstanceofChecks() throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/equbik/framework/perform/ElementActionPerform.java"));

        assertFalse(source.contains("Class.forName"));
        assertFalse(source.contains("instanceof"));
    }

}
