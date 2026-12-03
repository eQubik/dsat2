package com.equbik.dsat;

import java.util.List;

/**
 * Everything that is wrong with the scenarios, collected before anything is started.
 **/
public class ValidationException extends DsatException {

    private final List<String> problems;

    public ValidationException(List<String> problems) {
        super(message(problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }

    private static String message(List<String> problems) {
        StringBuilder message = new StringBuilder("Validation failed, " + problems.size() + " problem(s):");
        for (String problem : problems) {
            message.append(System.lineSeparator()).append("  - ").append(problem);
        }
        return message.toString();
    }

}
