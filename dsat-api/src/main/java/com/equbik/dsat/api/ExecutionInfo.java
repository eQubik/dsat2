package com.equbik.dsat.api;

/**
 * Names of the place an action is running at, for messages and reports.
 **/
public record ExecutionInfo(String scenario, String step, String element, String executor) {

}
