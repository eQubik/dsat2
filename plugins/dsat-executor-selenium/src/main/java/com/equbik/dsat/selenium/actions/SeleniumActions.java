package com.equbik.dsat.selenium.actions;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionProvider;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.legacy.Execution;
import com.equbik.dsat.api.legacy.LegacyBridge;
import com.equbik.dsat.api.legacy.TakeAction;
import com.equbik.dsat.selenium.SeleniumBrowser;
import com.equbik.dsat.selenium.actions.advanced.AWebElement;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class SeleniumActions implements ActionProvider {

    /*
     * SeleniumActions class registers the existing Selenium action classes by their simple names
     */

    private final Map<String, Supplier<Action>> actions = new TreeMap<>();

    public SeleniumActions() {
        add(ChangeBrowserTab.class);
        add(ClickElement.class);
        add(ClickEnter.class);
        add(ClickJS.class);
        add(ClickStaleElement.class);
        add(ClickTab.class);
        add(DefaultFrame.class);
        add(EnterByPIN.class);
        add(FocusAndClick.class);
        add(GetLocalStorage.class);
        add(GetSimpleText.class);
        add(IframeSwitch.class);
        add(JSExecutor.class);
        add(RobotEnter.class);
        add(RobotKeys.class);
        add(SendKeys.class);
        add(SetCurrentWindow.class);
        add(ThreadSleep.class);
        add(UploadFile.class);
    }

    @Override
    public String executorType() {
        return "selenium";
    }

    @Override
    public Map<String, Supplier<Action>> actions() {
        return actions;
    }

    // Legacy shape: (Execution, Element, AWebElement[, ScenarioContext])
    private void add(Class<? extends TakeAction> type) {
        actions.put(type.getSimpleName(), LegacyBridge.bridge(type,
                new Class<?>[]{Execution.class, Element.class, AWebElement.class}, context -> {
                    SeleniumBrowser browser = context.session(SeleniumBrowser.class);
                    return new Object[]{browser, context.element(), new AWebElement(browser)};
                }));
    }

}
