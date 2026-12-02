package com.equbik.framework.environments;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Highlight {

    /*
     * Highlight class is the "highlight" section of a Selenium executor config
     */

    private String color;
    private int border;

}
