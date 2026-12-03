package com.equbik.framework.plugins;

import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.PluginRegistry;
import com.equbik.framework.behavior.restassured.RestActions;
import com.equbik.framework.executors.RestAssured;

/**
 * The RestAssured executor and its actions (see {@link SeleniumPlugin}).
 **/
public class RestAssuredPlugin implements DsatPlugin {

    @Override
    public String id() {
        return "restassured";
    }

    @Override
    public void register(PluginRegistry registry) {
        registry.executor(new RestAssured());
        registry.actions(new RestActions());
    }

}
