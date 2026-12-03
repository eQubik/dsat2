package com.equbik.dsat.api;

/**
 * Where a scenario was read from, for error messages. The line is 0 when the format does not know it.
 **/
public record SourceInfo(String location, int line) {

    public static SourceInfo unknown() {
        return new SourceInfo(null, 0);
    }

    @Override
    public String toString() {
        if (location == null) {
            return "unknown source";
        }
        return line > 0 ? location + ":" + line : location;
    }

}
