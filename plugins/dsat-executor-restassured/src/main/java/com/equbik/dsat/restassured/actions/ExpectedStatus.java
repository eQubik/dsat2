package com.equbik.dsat.restassured.actions;

import java.util.ArrayList;
import java.util.List;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

final class ExpectedStatus {

    /*
     * ExpectedStatus class decides whether an HTTP status code is what the element expects. Without the
     * "expected_status" attribute a response is accepted below 400. The attribute is a comma-separated list of
     * codes ("404") or classes ("4xx"): "404,409", "2xx,404"; then only those statuses are accepted
     */

    static final String ATTRIBUTE = "expected_status";

    private final List<String> allowed;
    private final String text;

    private ExpectedStatus(List<String> allowed, String text) {
        this.allowed = allowed;
        this.text = text;
    }

    static ExpectedStatus of(String attribute) {
        if (attribute == null) {
            return new ExpectedStatus(null, "below 400");
        }
        List<String> allowed = new ArrayList<>();
        for (String part : attribute.split(",", -1)) {
            String item = part.trim().toLowerCase();
            if (!item.matches("[1-5][0-9]{2}|[1-5]xx")) {
                throw new IllegalArgumentException("Wrong " + ATTRIBUTE + " '" + attribute
                        + "': expected codes (404) or classes (4xx) separated by commas");
            }
            allowed.add(item);
        }
        return new ExpectedStatus(allowed, attribute.trim());
    }

    boolean accepts(int status) {
        if (allowed == null) {
            return status < 400;
        }
        String code = String.valueOf(status);
        return allowed.stream().anyMatch(item -> item.equals(code) || item.equals(code.charAt(0) + "xx"));
    }

    String describe() {
        return text;
    }

}
