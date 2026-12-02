package com.equbik.framework.executors;

import com.equbik.dsat.api.ExecutorConfig;
import com.equbik.dsat.api.ExecutorPlugin;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.environments.SeleniumConfig;
import com.equbik.framework.environments.SeleniumLocalConfig;
import com.equbik.framework.environments.SeleniumRemoteConfig;
import com.equbik.framework.executions.SeleniumBrowser;
import com.equbik.framework.executions.drivers.chrome.ChromeLocal;
import com.equbik.framework.executions.drivers.chrome.ChromeRemote;
import com.equbik.framework.executors.exceptions.ExecutorException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.openqa.selenium.WebDriver;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class Selenium implements ExecutorPlugin {

    /*
     * Selenium class is the executor plug-in of the "selenium" type. It binds the raw environment entry,
     * checks it and opens a browser. Local or remote is its own decision, made by the entry's "remote" flag
     */

    private static final Logger logger = Logger.getLogger(Selenium.class.getName());

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Mode {
        public boolean remote;
    }

    @Override
    public String type() {
        return "selenium";
    }

    @Override
    public ExecutorSession open(ExecutorConfig config, ScenarioContext context) {
        if (config.as(Mode.class).remote) {
            SeleniumRemoteConfig remote = config.as(SeleniumRemoteConfig.class);
            String hostName = hostName(remote);
            String hostPort = hostPort(remote);
            long waitSec = waitSec(remote);
            String resourceUrl = resourceUrl(remote);
            ChromeRemote.initializeDriver(hostName, hostPort, args(remote));
            return browser(ChromeRemote.getDriver(), remote, waitSec, resourceUrl);
        }
        SeleniumLocalConfig local = config.as(SeleniumLocalConfig.class);
        String driverPath = driverPath(local);
        String chromiumPath = chromiumPath(local);
        long waitSec = waitSec(local);
        String resourceUrl = resourceUrl(local);
        ChromeLocal.initializeDriver(driverPath, chromiumPath, args(local));
        return browser(ChromeLocal.getDriver(), local, waitSec, resourceUrl);
    }

    private SeleniumBrowser browser(WebDriver driver, SeleniumConfig config, long waitSec, String resourceUrl) {
        SeleniumBrowser browser = new SeleniumBrowser(driver, waitSec, config.isQuitDriver(),
                config.getHighlight(), config.getSleep());
        driver.get(resourceUrl);
        driver.manage().window().maximize();
        return browser;
    }

    private List<String> args(SeleniumConfig config) {
        return config.getArgs() != null ? config.getArgs() : new ArrayList<>();
    }

    private String resourceUrl(SeleniumConfig config) {
        if (config.getResourceUrl() != null) {
            return config.getResourceUrl();
        }
        logger.warning("Resource url can't be a null value. Execution is being skipped.");
        throw new ExecutorException("Resource url can't be a null value");
    }

    private long waitSec(SeleniumConfig config) {
        if (config.getWait() != null) {
            try {
                return Long.parseLong(config.getWait());
            } catch (NumberFormatException e) {
                logger.warning("Wait should be a number value. Execution is being skipped.");
                throw new ExecutorException("Wait should be a number value");
            }
        }
        logger.warning("Wait can't be a null value. Execution is being skipped.");
        throw new ExecutorException("Wait can't be a null value");
    }

    private String driverPath(SeleniumLocalConfig config) {
        if (config.getDriver() != null) {
            return config.getDriver();
        }
        logger.warning("Driver path can't be a null value when remote set false. Execution is being skipped.");
        throw new ExecutorException("Driver path can't be a null value when remote set false");
    }

    private String chromiumPath(SeleniumLocalConfig config) {
        if (!config.getDriver().contains("chrome")) {
            return null;
        }
        if (config.getChromium() != null) {
            return config.getChromium();
        }
        logger.warning("Chromium path can't be a null value when driver is chrome. Execution is being skipped.");
        throw new ExecutorException("Chromium path can't be a null value when driver is chrome");
    }

    private String hostName(SeleniumRemoteConfig config) {
        if (config.getHostName() != null) {
            return config.getHostName();
        }
        logger.warning("Hub's hostname can't be a null value when remote set true. Execution is being skipped.");
        throw new ExecutorException("Hub's hostname can't be a null value when remote set true");
    }

    private String hostPort(SeleniumRemoteConfig config) {
        if (config.getHostPort() != null) {
            return config.getHostPort();
        }
        logger.warning("Hub's port can't be a null value when remote set true. Execution is being skipped.");
        throw new ExecutorException("Hub's port can't be a null value when remote set true");
    }

}
