package com.equbik.framework.plugins;

import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.PluginRegistry;
import com.equbik.framework.behavior.selenium.SeleniumActions;
import com.equbik.framework.executors.Selenium;

/**
 * The Selenium executor and its actions. It is a plug-in of the same module for now and moves to its own
 * module later (decision 8.1); a user builds the same plug-in against the API.
 **/
public class SeleniumPlugin implements DsatPlugin {

    @Override
    public String id() {
        return "selenium";
    }

    @Override
    public void register(PluginRegistry registry) {
        registry.executor(new Selenium());
        registry.actions(new SeleniumActions());
    }

}
