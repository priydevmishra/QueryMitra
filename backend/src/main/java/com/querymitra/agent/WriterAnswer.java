package com.querymitra.agent;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/**
 * What the SQL Writer agent returns (structured output: the model must answer in this shape).
 * Either a query ({@code kind = SQL}) or a clarifying question ({@code kind = CLARIFY}).
 *
 * @param kind            SQL when the question is clear, CLARIFY when different meanings would change the answer
 * @param sql             one MySQL SELECT query (empty when kind is CLARIFY)
 * @param assumptions     plain-English assumptions the query makes (empty when kind is CLARIFY)
 * @param clarifyQuestion the question to ask the user (empty when kind is SQL)
 * @param options         2 to 4 possible meanings the data supports (empty when kind is SQL)
 */
public record WriterAnswer(
        @JsonPropertyDescription("SQL if the question is clear enough to answer, CLARIFY if different readings would give different answers.")
        Kind kind,
        @JsonPropertyDescription("One MySQL SELECT query that answers the question. Empty string when kind is CLARIFY.")
        String sql,
        @JsonPropertyDescription("Every assumption the query makes, in plain English. Empty list when kind is CLARIFY.")
        List<String> assumptions,
        @JsonPropertyDescription("A short question for the user. Empty string when kind is SQL.")
        String clarifyQuestion,
        @JsonPropertyDescription("2 to 4 possible meanings the data supports. Empty list when kind is SQL.")
        List<Option> options) {

    public enum Kind { SQL, CLARIFY }

    /**
     * One possible meaning of an unclear question.
     *
     * @param label   a few words for the button, e.g. "Most revenue"
     * @param meaning one line saying exactly what would be calculated
     * @param uses    the tables or table.column names this meaning needs, e.g. "orders.unit_price"
     */
    public record Option(
            @JsonPropertyDescription("A few words for the button, for example 'Most revenue'.")
            String label,
            @JsonPropertyDescription("One line saying exactly what would be calculated.")
            String meaning,
            @JsonPropertyDescription("Tables or table.column names this meaning needs, for example 'orders.unit_price'.")
            List<String> uses) {
    }

    public List<String> assumptionsOrEmpty() {
        return assumptions == null ? List.of() : assumptions;
    }

    public List<Option> optionsOrEmpty() {
        return options == null ? List.of() : options;
    }
}
