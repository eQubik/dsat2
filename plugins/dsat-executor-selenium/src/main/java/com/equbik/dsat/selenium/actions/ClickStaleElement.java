package com.equbik.dsat.selenium.actions;

import com.equbik.dsat.api.legacy.TakeAction;
import com.equbik.dsat.selenium.actions.advanced.AWebElement;
import com.equbik.dsat.api.legacy.Execution;
import com.equbik.dsat.selenium.SeleniumBrowser;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.legacy.StatusMessage;
import com.equbik.dsat.api.Status;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.HashMap;
import java.util.Map;

public class ClickStaleElement implements TakeAction {

    private final WebDriver driver;
    private final WebDriverWait wait;
    private final Element element;
    private final AWebElement aWebElement;
    private final Map<String, String> additionalMessage = new HashMap<>();

    public ClickStaleElement(Execution execution, Element element, AWebElement advancedElement) {
        SeleniumBrowser browser = (SeleniumBrowser) execution;
        this.driver = browser.getDriver();
        this.wait = browser.getWait();
        this.element = element;
        this.aWebElement = advancedElement;
    }

    private static final int ATTEMPTS = 3;

    @Override
    public ActionResult takeAction() {
        ActionResult result = new ActionResult();
        StatusMessage statusMessage;
        try {
            StaleElementReferenceException lastStale = null;
            for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
                try {
                    // Found again on every attempt: a stale reference can't be clicked, however often it is tried
                    WebElement webElement = wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(element.getMarker())));
                    aWebElement.getElement(driver, webElement).click();
                    statusMessage = new StatusMessage(Status.Success, element, this.getClass().getSimpleName());
                    return result.additional(Status.Success, statusMessage.getStatusMessage().trim(), content());
                } catch (StaleElementReferenceException e) {
                    lastStale = e;
                }
            }
            additionalMessage.put("error", "The element stayed stale after " + ATTEMPTS + " attempts: "
                    + lastStale.getMessage());
            statusMessage = new StatusMessage(Status.Failed, element, this.getClass().getSimpleName(), additionalMessage);
            return result.additional(Status.Failed, statusMessage.getStatusMessage().trim(), content());
        } catch (Exception e) {
            additionalMessage.put("error", e.getMessage());
            statusMessage = new StatusMessage(Status.Failed, element, this.getClass().getSimpleName(), additionalMessage);
            return result.additional(Status.Failed, statusMessage.getStatusMessage().trim(), content());
        }
    }

    private Map<String, String> content() {
        return DriverContent.of(driver);
    }

}
