package com.equbik.dsat.api;

import java.util.Map;

/**
 * One scenario input as the user gave it. {@code type} is the explicit prefix ({@code yaml:suite.yml}) or null when
 * the format is to be chosen by the source plug-ins.
 **/
public record InputRef(String type, String location, Map<String, String> options) {

    public InputRef {
        options = options == null ? Map.of() : Map.copyOf(options);
    }

    public InputRef(String location) {
        this(null, location, Map.of());
    }

}
