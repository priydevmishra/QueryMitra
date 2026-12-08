package com.querymitra.agent;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/**
 * What the Verifier agent returns.
 *
 * @param ok       true when the SQL answers the question correctly
 * @param problems what is wrong, in plain English (empty when ok)
 */
public record Verdict(
        @JsonPropertyDescription("true if the SQL correctly answers the question, false if it has a real problem.")
        boolean ok,
        @JsonPropertyDescription("Each real problem in one sentence, for example 'Revenue is double counted because payments are joined before SUM'. Empty list when ok is true.")
        List<String> problems) {

    public List<String> problemsOrEmpty() {
        return problems == null ? List.of() : problems;
    }
}
