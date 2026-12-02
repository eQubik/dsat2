package com.equbik.dsat.api;

import com.equbik.framework.services.dictionaries.Status;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

record SimpleActionResult(Status status, String message, Map<String, String> details,
                          List<Attachment> attachments) implements ActionResult {

    SimpleActionResult(Status status, String message, Map<String, String> details) {
        this(status, message == null ? "" : message,
                Collections.unmodifiableMap(new LinkedHashMap<>(details == null ? Map.of() : details)), List.of());
    }

}
