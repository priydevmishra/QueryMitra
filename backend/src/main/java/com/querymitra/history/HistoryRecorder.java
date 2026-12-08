package com.querymitra.history;

import com.querymitra.agent.SqlWriter;
import com.querymitra.service.AskEvent;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sits between the question service and the browser. It passes every event on unchanged and saves
 * one history entry when the question ends: answered, needs a clarification, or failed.
 * A problem saving history is logged and never breaks the answer.
 */
public class HistoryRecorder implements Consumer<AskEvent> {

    private static final Logger log = LoggerFactory.getLogger(HistoryRecorder.class);

    private final HistoryStore store;
    private final String question;
    private final List<SqlWriter.Clarification> clarifications;
    private final Consumer<AskEvent> next;
    private boolean saved;

    public HistoryRecorder(HistoryStore store, String question, List<SqlWriter.Clarification> clarifications,
                           Consumer<AskEvent> next) {
        this.store = store;
        this.question = question;
        this.clarifications = clarifications;
        this.next = next;
    }

    @Override
    public void accept(AskEvent event) {
        next.accept(event);
        switch (event) {
            case AskEvent.Result r -> save(HistoryEntry.Outcome.ANSWERED, r.sql(), r.assumptions(),
                    r.result().rowCount(), null);
            case AskEvent.Clarification c -> save(HistoryEntry.Outcome.NEEDS_CLARIFICATION, null, List.of(),
                    null, c.clarifyQuestion());
            case AskEvent.Failure f -> save(HistoryEntry.Outcome.FAILED, f.lastSql(), List.of(), null, f.message());
            default -> { }
        }
    }

    private void save(HistoryEntry.Outcome outcome, String sql, List<String> assumptions, Integer rows, String message) {
        if (saved) {
            return;
        }
        saved = true;
        try {
            store.save(new HistoryEntry(null, Instant.now(), question, clarifications, outcome, sql, assumptions,
                    rows, message));
        } catch (RuntimeException e) {
            log.warn("Could not save the question to history", e);
        }
    }
}
