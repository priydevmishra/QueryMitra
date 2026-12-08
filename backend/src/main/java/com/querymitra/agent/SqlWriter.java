package com.querymitra.agent;

import java.time.LocalDate;
import java.util.List;

/**
 * Turns a question into SQL, or asks what the user meant. An interface so tests can use a fake
 * writer instead of a real LLM.
 */
public interface SqlWriter {

    /** A query that failed earlier, and why. Sent back so the model can fix its own mistake. */
    record FailedAttempt(String sql, String problem) {
    }

    /** A clarifying question we asked earlier, and the user's answer. */
    record Clarification(String question, String answer) {
    }

    /**
     * Everything the writer may see. Note what is missing: no result rows, no sample data.
     *
     * @param question       the user's question
     * @param schemaText     the selected tables, from {@link com.querymitra.schema.SchemaPrompt}
     * @param glossaryText   the user's business terms (may be empty)
     * @param today          the date "today" means
     * @param clarifications questions already asked and answered for this question
     * @param failedAttempts earlier tries for this question (empty on the first try)
     */
    record Request(String question, String schemaText, String glossaryText, LocalDate today,
                   List<Clarification> clarifications, List<FailedAttempt> failedAttempts) {
    }

    WriterAnswer write(Request request);
}
