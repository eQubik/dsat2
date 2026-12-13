package com.equbik.dsat.selenium.actions;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.legacy.Execution;
import com.equbik.dsat.api.legacy.TakeAction;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.testing.MapScenarioContext;
import com.equbik.dsat.selenium.SeleniumBrowser;
import com.equbik.dsat.selenium.actions.advanced.AWebElement;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Interactive;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The actions that need no real browser, run against a fake WebDriver that records what they call.
 * RobotEnter and RobotKeys are not here: java.awt.Robot needs a display.
 **/
class SeleniumActionsTest {

    private interface Maker {
        TakeAction make(Execution execution, Element element, AWebElement advanced);
    }

    private final List<String> calls = new ArrayList<>();
    private final Set<String> windows = new LinkedHashSet<>();
    private String failOn;
    private Object scriptResult;
    private final WebElement webElement = proxy(WebElement.class, (proxy, method, args) -> {
        calls.add(method.getName() + describe(args));
        if (method.getName().equals(failOn)) {
            throw new IllegalStateException("fake " + failOn + " failed");
        }
        return switch (method.getName()) {
            case "getText" -> "hello";
            case "isDisplayed", "isEnabled" -> true;
            default -> basic(proxy, method, args);
        };
    });
    private final WebDriver.TargetLocator locator = proxy(WebDriver.TargetLocator.class, (proxy, method, args) -> {
        calls.add("switchTo." + method.getName() + describe(args));
        return method.getReturnType() == WebDriver.class ? this.driver : basic(proxy, method, args);
    });
    private final WebDriver driver = (WebDriver) proxy(
            new Class<?>[]{WebDriver.class, JavascriptExecutor.class, Interactive.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "findElement":
                        return webElement;
                    case "switchTo":
                        return locator;
                    case "getWindowHandles":
                        return windows;
                    case "getWindowHandle":
                        return "w1";
                    case "executeScript":
                        calls.add("executeScript[" + args[0] + "]" + describe((Object[]) args[1]));
                        return scriptResult;
                    case "perform":
                        calls.add("actions");
                        return null;
                    default:
                        return basic(proxy, method, args);
                }
            });
    private final SeleniumBrowser browser = new SeleniumBrowser(driver, 1, false, null, null);

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) proxy(new Class<?>[]{type}, handler);
    }

    private static Object proxy(Class<?>[] types, InvocationHandler handler) {
        return Proxy.newProxyInstance(SeleniumActionsTest.class.getClassLoader(), types, handler);
    }

    private static Object basic(Object proxy, Method method, Object[] args) {
        return switch (method.getName()) {
            case "toString" -> "fake proxy";
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
        };
    }

    private static String describe(Object[] args) {
        return args == null ? "" : Arrays.deepToString(args);
    }

    private Element element(String marker, String code, String value) {
        return new Element(7, "scn", "st", "el", marker, "x", code, value, null);
    }

    private ActionResult run(Maker maker, Element element) {
        return maker.make(browser, element, new AWebElement(browser)).takeAction();
    }

    private static String info(ActionResult result) {
        return result.getExecutionContent().toString();
    }

    @Test
    void clickElementClicks() {
        assertEquals(Status.Success, run(ClickElement::new, element("//b", "", "")).getStatus());
        assertTrue(calls.contains("click"), calls.toString());
    }

    @Test
    void aFailingActionIsFailedWithTheErrorAndStopsThere() {
        failOn = "click";

        ActionResult result = run(ClickElement::new, element("//b", "", ""));

        assertEquals(Status.Failed, result.getStatus());
        assertTrue(info(result).contains("fake click failed"), info(result));
    }

    @Test
    void sendKeysTypesTheValue() {
        assertEquals(Status.Success, run(SendKeys::new, element("//i", "", "typed text")).getStatus());
        assertTrue(calls.contains("sendKeys[[typed text]]"), calls.toString());
    }

    @Test
    void clickEnterPressesEnter() {
        assertEquals(Status.Success, run(ClickEnter::new, element("//i", "", "")).getStatus());
        assertTrue(calls.stream().anyMatch(call -> call.startsWith("sendKeys") && call.contains("\uE007")), calls.toString());
    }

    @Test
    void clickJsClicksThroughTheScript() {
        assertEquals(Status.Success, run(ClickJS::new, element("//b", "", "")).getStatus());
        assertTrue(calls.contains("executeScript[arguments[0].click();][fake proxy]"), calls.toString());
    }

    @Test
    void jsExecutorRunsTheCodeOfTheElementOnTheFoundElement() {
        assertEquals(Status.Success, run(JSExecutor::new, element("//b", "arguments[0].remove();", "")).getStatus());
        assertTrue(calls.contains("executeScript[arguments[0].remove();][fake proxy]"), calls.toString());
    }

    @Test
    void getSimpleTextReportsTheText() {
        ActionResult result = run(GetSimpleText::new, element("//p", "", ""));

        assertEquals(Status.Success, result.getStatus());
        assertTrue(info(result).contains("hello"), info(result));
    }

    @Test
    void iframeSwitchSwitchesToTheFrameAndDefaultFrameBack() {
        assertEquals(Status.Success, run(IframeSwitch::new, element("//iframe", "", "")).getStatus());
        assertEquals(Status.Success, run(DefaultFrame::new, element("", "", "")).getStatus());

        assertTrue(calls.contains("switchTo.frame[fake proxy]"), calls.toString());
        assertTrue(calls.contains("switchTo.defaultContent"), calls.toString());
    }

    @Test
    void setCurrentWindowRemembersTheHandleAndChangeBrowserTabSwitchesToTheOtherWindow() {
        assertEquals(Status.Success, run(SetCurrentWindow::new, element("", "", "")).getStatus());
        assertEquals(Set.of("w1"), browser.getTabs());

        windows.addAll(List.of("w1", "w2"));
        assertEquals(Status.Success, run(ChangeBrowserTab::new, element("", "", "")).getStatus());

        assertEquals(List.of("switchTo.window[w2]"), calls.stream().filter(call -> call.startsWith("switchTo.window")).toList());
    }

    @Test
    void threadSleepWaitsForTheSecondsOfTheValueAndRejectsNonsense() {
        assertEquals(Status.Success, run(ThreadSleep::new, element("", "", "0")).getStatus());
        assertEquals(Status.Failed, run(ThreadSleep::new, element("", "", "soon")).getStatus());
    }

    @Test
    void uploadFileSendsTheAbsolutePathOfTheFile() {
        assertEquals(Status.Success, run(UploadFile::new, element("//input", "", "report.txt")).getStatus());

        String path = new File("report.txt").getAbsolutePath();
        assertTrue(calls.contains("sendKeys[[" + path + "]]"), calls.toString());
    }

    @Test
    void clickTabPressesTabThroughTheActions() {
        assertEquals(Status.Success, run(ClickTab::new, element("", "", "")).getStatus());
        assertTrue(calls.contains("actions"), calls.toString());
    }

    @Test
    void focusAndClickMovesToTheElementAndClicks() {
        assertEquals(Status.Success, run(FocusAndClick::new, element("//b", "", "")).getStatus());
        assertTrue(calls.contains("actions"), calls.toString());
        assertTrue(calls.contains("click"), calls.toString());
    }

    @Test
    void getLocalStorageStoresTheItemInTheScenarioContext() {
        scriptResult = "token-1";
        ScenarioContext context = new MapScenarioContext();

        ActionResult result = new GetLocalStorage(browser, element("auth", "", ""), new AWebElement(browser), context)
                .takeAction();

        assertEquals(Status.Success, result.getStatus());
        assertEquals("token-1", context.get("element.7.value", String.class).orElseThrow());
        assertTrue(calls.contains("executeScript[return window.localStorage.getItem(arguments[0]);][auth]"),
                calls.toString());
    }

}
