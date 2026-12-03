package com.equbik.dsat.api;

/**
 * Today's {@code "elements": ["x"]}: a name resolved first in the scenario's inline dictionary, then in storage
 * by scenario, step and name (decision 8.4).
 **/
public record ElementRef(String name) implements StepItem {
}
