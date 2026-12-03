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
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.HashMap;
import java.util.Map;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class FocusAndClick implements TakeAction {

    private final WebDriver driver;
    private final WebDriverWait wait;
    private final Element element;
    private final AWebElement aWebElement;
    private final Map<String, String> additionalMessage = new HashMap<>();

    public FocusAndClick(Execution execution, Element element, AWebElement advancedElement) {
        SeleniumBrowser browser = (SeleniumBrowser) execution;
        this.driver = browser.getDriver();
        this.wait = browser.getWait();
        this.element = element;
        this.aWebElement = advancedElement;
    }

    @Override
    public ActionResult takeAction() {
        ActionResult result = new ActionResult();
        StatusMessage statusMessage;
        try {
            WebElement webElement = wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(element.getMarker())));
            WebElement modifiedWebElement = aWebElement.getElement(driver, webElement);
            Actions action = new Actions(driver);
            action.moveToElement(modifiedWebElement).perform();
            modifiedWebElement = wait.until(ExpectedConditions.elementToBeClickable(modifiedWebElement));
            modifiedWebElement.click();
            statusMessage = new StatusMessage(Status.Success, element, this.getClass().getSimpleName());
            return result.additional(Status.Success, statusMessage.getStatusMessage().trim(), content());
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
