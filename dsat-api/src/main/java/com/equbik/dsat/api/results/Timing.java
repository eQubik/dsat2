package com.equbik.dsat.api.results;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class Timing {

    /*
     * Timing class holds the time stamps of the results: UTC, the same text format as the start and end of an
     * action, and the duration between two of them
     */

    private Timing() {
    }

    public static String now() {
        return LocalDateTime.now(ZoneOffset.UTC).toString();
    }

    /**
     * @return the milliseconds from start to end (never negative), or null when one of them is missing or is not
     * a time stamp, e.g. the element has not finished
     **/
    public static Long millisBetween(String start, String end) {
        if (start == null || end == null) {
            return null;
        }
        try {
            return Math.max(0L, Duration.between(LocalDateTime.parse(start), LocalDateTime.parse(end)).toMillis());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

}
