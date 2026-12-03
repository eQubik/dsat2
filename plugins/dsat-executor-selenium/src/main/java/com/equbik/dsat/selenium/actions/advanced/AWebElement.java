package com.equbik.dsat.selenium.actions.advanced;

import com.equbik.dsat.selenium.config.Highlight;
import com.equbik.dsat.selenium.config.Sleep;
import com.equbik.dsat.selenium.SeleniumBrowser;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class AWebElement {

    /*
     * AWebElement class. A stands for Advanced, means that you can inject advanced options, like Global sleep and
     * highlighting all the used in scenario elements
     */

    private final GlobalHighlight globalHighlight;
    private final GlobalSleep globalSleep;

    public AWebElement(SeleniumBrowser browser){
        Highlight highlight = browser.getHighlight();
        Sleep sleep = browser.getSleep();
        this.globalHighlight = (highlight != null) ? new GlobalHighlight(highlight) : new GlobalHighlight();
        this.globalSleep = (sleep != null) ? new GlobalSleep(sleep) : new GlobalSleep();
    }

    public WebElement getElement(WebDriver driver, WebElement element) {
        globalHighlight.highlightElement(driver, element);
        globalSleep.threadSleep();
        return element;
    }

}
