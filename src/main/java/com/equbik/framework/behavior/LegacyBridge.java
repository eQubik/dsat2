package com.equbik.framework.behavior;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.behavior.selenium.advanced.AWebElement;
import com.equbik.framework.executions.Execution;
import com.equbik.framework.executions.RestAssuredSetup;
import com.equbik.framework.executions.SeleniumBrowser;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.output_models.ActionResult;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class LegacyBridge {

    /*
     * LegacyBridge class wraps the existing TakeAction classes into the Action contract. Reflection lives only here
     * and goes away action by action when the classes are reworked
     */

    private LegacyBridge() {
    }

    // Selenium shape: (Execution, Element, AWebElement[, ScenarioContext])
    public static Supplier<Action> selenium(Class<? extends TakeAction> type) {
        Shape shape = shape(type, Execution.class, Element.class, AWebElement.class);
        return () -> context -> {
            SeleniumBrowser browser = context.session(SeleniumBrowser.class);
            return run(create(shape, context, browser, context.element(), new AWebElement(browser)));
        };
    }

    // RestAssured shape: (Execution, Element[, ScenarioContext])
    public static Supplier<Action> restAssured(Class<? extends TakeAction> type) {
        Shape shape = shape(type, Execution.class, Element.class);
        return () -> context -> {
            RestAssuredSetup setup = context.session(RestAssuredSetup.class);
            return run(create(shape, context, setup, context.element()));
        };
    }

    private static com.equbik.dsat.api.ActionResult run(TakeAction action) {
        ActionResult legacy = action.takeAction();
        Map<String, String> details = new LinkedHashMap<>(legacy.getExecutionContent());
        String message = details.remove("actionInfo");
        return com.equbik.dsat.api.ActionResult.of(legacy.getStatus(), message, details);
    }

    // A class that stores outputs declares the same parameters plus a trailing ScenarioContext
    private record Shape(Constructor<? extends TakeAction> constructor, boolean withContext) {
    }

    private static Shape shape(Class<? extends TakeAction> type, Class<?>... parameters) {
        Class<?>[] withContext = Arrays.copyOf(parameters, parameters.length + 1);
        withContext[parameters.length] = ScenarioContext.class;
        try {
            return new Shape(type.getDeclaredConstructor(withContext), true);
        } catch (NoSuchMethodException ignored) {
            // the plain shape follows
        }
        try {
            return new Shape(type.getDeclaredConstructor(parameters), false);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Action class " + type.getName() + " has no expected constructor", e);
        }
    }

    private static TakeAction create(Shape shape, ActionContext context, Object... arguments) {
        Object[] all = arguments;
        if (shape.withContext()) {
            all = Arrays.copyOf(arguments, arguments.length + 1);
            all[arguments.length] = context.scenario();
        }
        try {
            return shape.constructor().newInstance(all);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Action class Constructor creation error: " + e.getCause(), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Action class Constructor creation error: " + e, e);
        }
    }

}
