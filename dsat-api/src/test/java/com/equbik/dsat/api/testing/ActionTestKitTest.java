package com.equbik.dsat.api.testing;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionResult;
import com.equbik.dsat.api.DsatAction;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.Status;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ActionTestKitTest {

    @DsatAction(executor = "demo", name = "Remember")
    static class Remember implements Action {
        @Override
        public ActionResult execute(com.equbik.dsat.api.ActionContext context) {
            Element element = context.element();
            context.scenario().put("seen." + element.getName(), element.attribute("kind").orElse("none"));
            return ActionResult.of(Status.Success, context.info().executor() + "/" + context.variables().get("$WHO"),
                    java.util.Map.of());
        }
    }

    private static Element element() {
        return new Element(1, "sc", "st", "greeting", "//h1", "Remember", "", "", "");
    }

    @Test
    void anActionRunsOnOneElementWithAFakeSession() {
        ActionTestKit kit = ActionTestKit.forExecutor("demo").variable("$WHO", "emil");
        Element element = element();
        element.getAttributes().put("kind", "heading");

        ActionResult result = kit.run(new Remember(), element);

        assertEquals(Status.Success, result.status());
        assertEquals("demo/emil", result.message());
        assertEquals("heading", kit.scenario().get("seen.greeting", String.class).orElseThrow());
    }

    @Test
    void theGivenSessionIsWhatTheActionSees() {
        StubExecution session = new StubExecution("demo");
        Action action = context -> {
            assertSame(session, context.session(StubExecution.class));
            return ActionResult.success();
        };

        assertEquals(Status.Success, ActionTestKit.with(session).run(action, element()).status());
    }

    @Test
    void servicesAreOptionalAndRegisteredPerKit() {
        ActionTestKit kit = ActionTestKit.forExecutor("demo").service(String.class, "clock");
        Action action = context -> ActionResult.of(Status.Success,
                context.service(String.class).orElse("none") + "/" + context.service(Integer.class).isPresent(),
                java.util.Map.of());

        assertEquals("clock/false", kit.run(action, element()).message());
    }

    @Test
    void anExceptionOfTheActionReachesTheTest() {
        Action action = context -> {
            throw new IllegalStateException("boom");
        };

        assertThrows(IllegalStateException.class, () -> ActionTestKit.forExecutor("demo").run(action, element()));
    }

}
