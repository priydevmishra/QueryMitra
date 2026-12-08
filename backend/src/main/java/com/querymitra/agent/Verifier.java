package com.querymitra.agent;

import java.time.LocalDate;
import java.util.List;

/** Checks a query against the question before it runs. An interface so tests can fake it. */
public interface Verifier {

    /**
     * What the verifier sees: the question and the SQL, never any rows.
     *
     * @param question       the user's question
     * @param clarifications what the user already told us they meant
     * @param schemaText     the tables the writer saw
     * @param glossaryText   the user's business terms (may be empty)
     * @param today          the date "today" means
     * @param sql            the validated SQL
     * @param assumptions    the writer's assumptions
     */
    record Request(String question, List<SqlWriter.Clarification> clarifications, String schemaText,
                   String glossaryText, LocalDate today, String sql, List<String> assumptions) {
    }

    Verdict verify(Request request);
}
