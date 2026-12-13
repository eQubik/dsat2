package com.equbik.dsat.api;

import java.util.Map;

/**
 * One scenario input as the user gave it. {@code type} is the explicit prefix ({@code yaml:suite.yml}) or null when
 * the format is to be chosen by the source plug-ins. {@code options} is reserved: it is carried to the source plug-in,
 * but nothing sets or reads it yet.
 **/
public record InputRef(String type, String location, Map<String, String> options) {

    public InputRef {
        options = options == null ? Map.of() : Map.copyOf(options);
    }

    public InputRef(String location) {
        this(null, location, Map.of());
    }

}
