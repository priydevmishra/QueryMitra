package com.querymitra.sql;

/**
 * Thrown when generated SQL breaks one of the validator's rules.
 *
 * @param rule short name of the rule that failed, for example "one-select" or "functions"
 */
public class SqlRejectedException extends RuntimeException {

    private final String rule;

    public SqlRejectedException(String rule, String message) {
        super(message);
        this.rule = rule;
    }

    public String rule() {
        return rule;
    }
}
