package com.equbik.dsat;

/**
 * The run can't be set up: an input can't be loaded, or something it needs is missing. Problems found by
 * validation are a {@link ValidationException}.
 **/
public class DsatException extends RuntimeException {

    public DsatException(String message) {
        super(message);
    }

    public DsatException(String message, Throwable cause) {
        super(message, cause);
    }

}
