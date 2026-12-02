package com.equbik.framework.behavior;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionContext;
import com.equbik.framework.behavior.selenium.advanced.AWebElement;
import com.equbik.framework.executions.Execution;
import com.equbik.framework.executions.RestAssuredSetup;
import com.equbik.framework.executions.SeleniumBrowser;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.output_models.ActionResult;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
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

    // Selenium shape: (Execution, Element, AWebElement)
    public static Supplier<Action> selenium(Class<? extends TakeAction> type) {
        Constructor<? extends TakeAction> constructor = constructor(type, Execution.class, Element.class, AWebElement.class);
        return () -> context -> {
            Environment environment = context.service(Environment.class)
                    .orElseThrow(() -> new IllegalStateException("Environment is not available for " + type.getSimpleName()));
            SeleniumBrowser browser = context.session(SeleniumBrowser.class);
            return run(create(constructor, browser, context.element(), new AWebElement(environment)));
        };
    }

    // RestAssured shape: (Execution, Element)
    public static Supplier<Action> restAssured(Class<? extends TakeAction> type) {
        Constructor<? extends TakeAction> constructor = constructor(type, Execution.class, Element.class);
        return () -> context -> {
            RestAssuredSetup setup = context.session(RestAssuredSetup.class);
            return run(create(constructor, setup, context.element()));
        };
    }

    private static com.equbik.dsat.api.ActionResult run(TakeAction action) {
        ActionResult legacy = action.takeAction();
        Map<String, String> details = new LinkedHashMap<>(legacy.getExecutionContent());
        String message = details.remove("actionInfo");
        return com.equbik.dsat.api.ActionResult.of(legacy.getStatus(), message, details);
    }

    private static Constructor<? extends TakeAction> constructor(Class<? extends TakeAction> type, Class<?>... parameters) {
        try {
            return type.getDeclaredConstructor(parameters);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Action class " + type.getName() + " has no expected constructor", e);
        }
    }

    private static TakeAction create(Constructor<? extends TakeAction> constructor, Object... arguments) {
        try {
            return constructor.newInstance(arguments);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Action class Constructor creation error: " + e.getCause(), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Action class Constructor creation error: " + e, e);
        }
    }

}
