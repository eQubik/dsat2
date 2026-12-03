package com.equbik.dsat.selenium;

import com.equbik.dsat.api.legacy.Execution;
import com.equbik.dsat.selenium.config.Highlight;
import com.equbik.dsat.selenium.config.Sleep;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class SeleniumBrowser implements Execution {

    /*
     * SeleniumBrowser class is an opened browser with the settings it was opened with (wait, highlight, sleep and
     * whether to quit the driver when the scenario ends). The Selenium executor plug-in creates it
     */

    private static final Logger logger = Logger.getLogger(SeleniumBrowser.class.getName());
    private final WebDriver driver;
    private final WebDriverWait wait;
    private final boolean isQuit;
    private final Highlight highlight;
    private final Sleep sleep;
    //Window handles remembered by SetCurrentWindow, in the order they were set; used to switch tabs
    private final Set<String> tabs = new LinkedHashSet<>();

    public SeleniumBrowser(WebDriver driver, long waitSec, boolean isQuit, Highlight highlight, Sleep sleep){
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(waitSec));
        this.isQuit = isQuit;
        this.highlight = highlight;
        this.sleep = sleep;
    }

    public WebDriver getDriver() {
        return driver;
    }

    public WebDriverWait getWait() {
        return wait;
    }

    public boolean isQuit() {
        return isQuit;
    }

    public Highlight getHighlight() {
        return highlight;
    }

    public Sleep getSleep() {
        return sleep;
    }

    public Set<String> getTabs() {
        return tabs;
    }

    @Override
    public String type() {
        return "selenium";
    }

    @Override
    public void close() {
        if (isQuit) {
            logger.info("Selenium browser is being closed");
            driver.quit();
        } else {
            logger.info("Selenium browser will stay active");
        }
    }

}
