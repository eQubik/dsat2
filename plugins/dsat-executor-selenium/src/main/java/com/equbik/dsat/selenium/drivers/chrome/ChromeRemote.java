package com.equbik.dsat.selenium.drivers.chrome;

import com.equbik.dsat.selenium.ExecutionException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.RemoteWebDriver;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.List;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class ChromeRemote {

    /*
     * ChromeRemote class is used to initialize the remote(selenium hub for example) chrome driver
     */

    private static final Logger logger = Logger.getLogger(ChromeRemote.class.getName());
    public static ThreadLocal<WebDriver> remoteChromeThreadLocal = new ThreadLocal<>();

    public static void initializeDriver(String hostName, String hostPort, List<String> args){
        ChromeOptions chromeOptions = new ChromeOptions();
        if (!args.isEmpty()) chromeOptions.addArguments(args);
        String hubUrl = hubUrl(hostName, hostPort);
        try {
            remoteChromeThreadLocal.set(new RemoteWebDriver(new URL(hubUrl), chromeOptions));
        } catch (MalformedURLException e) {
            logger.warning("Failed to connect to remote driver " + hubUrl + ". Execution is being skipped.");
            throw new ExecutionException("Failed to connect to remote driver " + hubUrl + ": " + e.getMessage());
        }
    }

    /**
     * The hub URL from {@code host_name} and {@code host_port}. The port may be written with its separator
     * (":4444/wd/hub", "/wd/hub") or without (4444, "4444/wd/hub"); a host without a scheme gets "http://".
     **/
    static String hubUrl(String hostName, String hostPort) {
        String host = hostName.trim();
        if (!host.contains("://")) {
            host = "http://" + host;
        }
        String port = hostPort.trim();
        if (port.startsWith(":") || port.startsWith("/")) {
            return host + port;
        }
        return (host.endsWith("/") ? host.substring(0, host.length() - 1) : host) + ":" + port;
    }

    public static WebDriver getDriver(){
        return remoteChromeThreadLocal.get();
    }

}
