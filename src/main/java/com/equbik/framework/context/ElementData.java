package com.equbik.framework.context;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ElementData {

    /*
     * ElementData class names the scenario context keys under which an element stores its output:
     * "element.<id>.id" for a created entity id, "element.<id>.value" for a read value such as a token.
     * ${ref:<id>.<field>} reads the same keys
     */

    public static final String ID = "id";
    public static final String VALUE = "value";

    private ElementData() {
    }

    public static String key(Object elementId, String field) {
        return "element." + elementId + "." + field;
    }

}
