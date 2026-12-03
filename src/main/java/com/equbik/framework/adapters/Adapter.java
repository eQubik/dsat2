package com.equbik.framework.adapters;

import com.equbik.framework.models.element_model.Element;

import java.util.List;
import java.util.Map;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public interface Adapter {

    /*
     * Adapter interface is the elements of one scenario grouped by step name. ElementIndex provides it for every
     * scenario from the rows an element source has read
     */

    Map<String, List<Element>> stepElements();

}
