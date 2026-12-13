package com.equbik.dsat.selenium;

import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.PluginRegistry;
import com.equbik.dsat.selenium.actions.SeleniumActions;
import com.equbik.dsat.selenium.Selenium;

/**
 * The Selenium executor and its actions, a plug-in module built against the API like any user plug-in.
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
