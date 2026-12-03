package com.equbik.dsat.testing;

import com.equbik.dsat.core.actions.ActionRegistry;
import com.equbik.dsat.core.adapters.ElementSourceRegistry;
import com.equbik.dsat.core.executors.ExecutorRegistry;
import com.equbik.dsat.restassured.RestAssured;
import com.equbik.dsat.restassured.actions.RestActions;
import com.equbik.dsat.selenium.Selenium;
import com.equbik.dsat.selenium.actions.SeleniumActions;
import com.equbik.dsat.sqlite.SqliteElementSourcePlugin;

/**
 * Registries with the standard plug-ins, for integration tests that need the real executors, actions and sources.
 **/
public final class BuiltIns {

    private BuiltIns() {
    }

    public static ExecutorRegistry executors() {
        ExecutorRegistry registry = new ExecutorRegistry();
        registry.register(new Selenium());
        registry.register(new RestAssured());
        return registry;
    }

    public static ActionRegistry actions() {
        ActionRegistry registry = new ActionRegistry();
        registry.register(new SeleniumActions());
        registry.register(new RestActions());
        return registry;
    }

    public static ElementSourceRegistry elementSources() {
        ElementSourceRegistry registry = ElementSourceRegistry.builtIn();
        registry.register(new SqliteElementSourcePlugin());
        return registry;
    }

}
