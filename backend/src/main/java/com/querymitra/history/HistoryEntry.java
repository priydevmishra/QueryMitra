package com.querymitra.history;

import com.querymitra.agent.SqlWriter;
import java.time.Instant;
import java.util.List;

/**
 * One question from the past. We save the question, the SQL and the outcome, never the result rows:
 * the data stays in your database, and asking again runs the query again.
 *
 * @param id             row id in the history database
 * @param askedAt        when the question was asked
 * @param question       the question as typed
 * @param clarifications the clarifying questions and answers given for it
 * @param outcome        how it ended
 * @param sql            the SQL that ran (or the last SQL tried, for a failure); may be null
 * @param assumptions    the writer's assumptions (empty if none)
 * @param rowCount       how many rows came back, for an answered question
 * @param message        the failure message or the clarifying question
 */
public record HistoryEntry(
        Long id,
        Instant askedAt,
        String question,
        List<SqlWriter.Clarification> clarifications,
        Outcome outcome,
        String sql,
        List<String> assumptions,
        Integer rowCount,
        String message) {

    public enum Outcome { ANSWERED, NEEDS_CLARIFICATION, FAILED }
}
