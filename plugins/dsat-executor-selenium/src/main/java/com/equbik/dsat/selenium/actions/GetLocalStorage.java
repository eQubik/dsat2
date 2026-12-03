package com.equbik.dsat.selenium.actions;

import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.legacy.TakeAction;
import com.equbik.dsat.selenium.actions.advanced.AWebElement;
import com.equbik.dsat.api.ElementData;
import com.equbik.dsat.api.legacy.Execution;
import com.equbik.dsat.selenium.SeleniumBrowser;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.legacy.StatusMessage;
import com.equbik.dsat.api.Status;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.html5.LocalStorage;
import org.openqa.selenium.remote.RemoteExecuteMethod;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.remote.html5.RemoteWebStorage;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.HashMap;
import java.util.Map;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class GetLocalStorage implements TakeAction {

    private final WebDriver driver;
    private final WebDriverWait wait;
    private final Element element;
    private final AWebElement aWebElement;
    private final ScenarioContext context;
    private final Map<String, String> additionalMessage = new HashMap<>();

    public GetLocalStorage(Execution execution, Element element, AWebElement advancedElement, ScenarioContext context) {
        SeleniumBrowser browser = (SeleniumBrowser) execution;
        this.driver = browser.getDriver();
        this.wait = browser.getWait();
        this.element = element;
        this.aWebElement = advancedElement;
        this.context = context;
    }

    @Override
    public ActionResult takeAction() {
        ActionResult result = new ActionResult();
        StatusMessage statusMessage;
        try {
            RemoteExecuteMethod executeMethod = new RemoteExecuteMethod((RemoteWebDriver) driver);
            RemoteWebStorage webStorage = new RemoteWebStorage(executeMethod);
            LocalStorage local = webStorage.getLocalStorage();
            context.put(ElementData.key(element.getId(), ElementData.VALUE), local.getItem(element.getMarker()));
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