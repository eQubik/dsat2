package com.equbik.dsat.api.legacy;

import com.equbik.dsat.api.results.ActionResult;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public interface TakeAction {

    /*
     * TakeAction interface should be implemented by those classes that are being used as an Action
     */

    ActionResult takeAction();

}