package com.equbik.framework.environments;

import java.util.List;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public interface SeleniumConfig {

    /*
     * SeleniumConfig interface is what local and remote Selenium configs have in common
     */

    String getResourceUrl();

    String getWait();

    List<String> getArgs();

    boolean isQuitDriver();

    Highlight getHighlight();

    Sleep getSleep();

}
