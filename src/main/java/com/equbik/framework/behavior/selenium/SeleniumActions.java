package com.equbik.framework.behavior.selenium;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ActionProvider;
import com.equbik.framework.behavior.LegacyBridge;
import com.equbik.framework.behavior.TakeAction;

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

    private void add(Class<? extends TakeAction> type) {
        actions.put(type.getSimpleName(), LegacyBridge.selenium(type));
    }

}
