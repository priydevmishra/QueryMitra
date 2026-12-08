package com.querymitra.schema;

/** Thrown when QueryMitra must not start. The message says what is wrong and how to fix it. */
public class StartupFailedException extends RuntimeException {

    private final String action;

    public StartupFailedException(String problem, String action) {
        super(problem);
        this.action = action;
    }

    public String action() {
        return action;
    }
}
