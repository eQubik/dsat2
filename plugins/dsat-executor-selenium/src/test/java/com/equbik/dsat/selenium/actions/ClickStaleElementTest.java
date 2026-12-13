package com.equbik.dsat.selenium.actions;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.selenium.SeleniumBrowser;
import com.equbik.dsat.selenium.actions.advanced.AWebElement;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;

import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClickStaleElementTest {

    private int finds;
    private int clicks;

    // Every findElement gives a new element; its click throws a stale exception for each true in the script
    private WebDriver driver(List<Boolean> staleOnClick) {
        Deque<Boolean> script = new ArrayDeque<>(staleOnClick);
        return (WebDriver) Proxy.newProxyInstance(WebDriver.class.getClassLoader(), new Class<?>[]{WebDriver.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("findElement")) {
                        finds++;
                        return Proxy.newProxyInstance(WebElement.class.getClassLoader(), new Class<?>[]{WebElement.class},
                                (elementProxy, elementMethod, elementArgs) -> {
                                    if (elementMethod.getName().equals("click")) {
                                        clicks++;
                                        if (Boolean.TRUE.equals(script.poll())) {
                                            throw new StaleElementReferenceException("stale");
                                        }
                                    }
                                    return null;
                                });
                    }
                    return null;
                });
    }

    private ActionResult click(List<Boolean> staleOnClick) {
        SeleniumBrowser browser = new SeleniumBrowser(driver(staleOnClick), 1, false, null, null);
        Element element = new Element();
        element.setName("click");
        element.setMarker("//button");
        return new ClickStaleElement(browser, element, new AWebElement(browser)).takeAction();
    }

    @Test
    void aSuccessfulClickHappensOnceAndTheActionEnds() {
        ActionResult result = click(List.of(false));

        assertEquals(Status.Success, result.getStatus());
        assertEquals(1, clicks);
    }

    @Test
    void aStaleElementIsFoundAgainAndClicked() {
        ActionResult result = click(List.of(true, true, false));

        assertEquals(Status.Success, result.getStatus());
        assertEquals(3, clicks);
        assertEquals(3, finds);
    }

    @Test
    void anElementThatStaysStaleFailsAfterThreeAttempts() {
        ActionResult result = click(List.of(true, true, true));

        assertEquals(Status.Failed, result.getStatus());
        assertEquals(3, clicks);
        assertTrue(result.getExecutionContent().toString().contains("stale"), result.getExecutionContent().toString());
    }

}
