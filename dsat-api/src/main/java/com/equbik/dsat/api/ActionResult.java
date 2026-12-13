package com.equbik.dsat.api;

import java.util.List;
import java.util.Map;

/**
 * Outcome of one action.
 **/
public interface ActionResult {

    static ActionResult success() {
        return new SimpleActionResult(Status.Success, "", Map.of());
    }

    static ActionResult failed(String message) {
        return new SimpleActionResult(Status.Failed, message, Map.of());
    }

    static ActionResult of(Status status, String message, Map<String, String> details) {
        return new SimpleActionResult(status, message, details);
    }

    Status status();

    String message();

    /**
     * E.g. exception, actual/expected values.
     **/
    Map<String, String> details();

    /**
     * Reserved: screenshots, response bodies. The engine does not read it yet, so attachments do not reach a report.
     **/
    List<Attachment> attachments();

}
