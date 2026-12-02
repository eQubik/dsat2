package com.equbik.framework.behavior.selenium;

import org.openqa.selenium.WebDriver;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

final class DriverContent {

    /*
     * DriverContent class adds the Selenium WebDriver information to the ActionResult
     */

    private DriverContent() {
    }

    static Map<String, String> of(WebDriver driver) {
        Map<String, String> content = new LinkedHashMap<>();
        content.put("title", driver.getTitle());
        content.put("current url", driver.getCurrentUrl());
        return content;
    }

}
