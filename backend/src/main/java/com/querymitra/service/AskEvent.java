package com.querymitra.service;

import com.querymitra.sql.QueryResult;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Events streamed to the browser while a question is answered (Server-Sent Events).
 * {@link #type()} becomes the SSE event name.
 */
public sealed interface AskEvent {

    String type();

    /** One live step, e.g. "Writing SQL" running, then done or failed. */
    record Step(String id, String label, String status, String detail) implements AskEvent {
        public static final String RUNNING = "running";
        public static final String DONE = "done";
        public static final String FAILED = "failed";

        @Override
        public String type() {
            return "step";
        }
    }

    /** The final answer: the SQL that ran, its assumptions, and the rows (for the browser only). */
    record Result(String question, String sql, List<String> assumptions, QueryResult result) implements AskEvent {
        @Override
        public String type() {
            return "result";
        }
    }

    /**
     * How to show the result: a Vega-Lite chart (spec without data; the browser adds the rows),
     * a single big number, or just the table.
     */
    record Chart(String kind, String reason, JsonNode spec) implements AskEvent {
        @Override
        public String type() {
            return "chart";
        }
    }

    /**
     * The question could mean different things. The browser shows the options as buttons and
     * sends the question again with the user's answer. Nothing ran against the database.
     */
    record Clarification(String clarifyQuestion, List<Option> options) implements AskEvent {
        public record Option(String label, String meaning) {
        }

        @Override
        public String type() {
            return "clarification";
        }
    }

    /** The question could not be answered. The message is honest about why. */
    record Failure(String message, String lastSql) implements AskEvent {
        @Override
        public String type() {
            return "failure";
        }
    }
}
