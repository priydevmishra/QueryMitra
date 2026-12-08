package com.querymitra.history;

import static org.assertj.core.api.Assertions.assertThat;

import com.querymitra.agent.SqlWriter;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class HistoryStoreTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void savesAndReadsBackNewestFirst(@TempDir Path dir) {
        HistoryStore store = new HistoryStore(dir.toString(), JSON);
        Instant t = Instant.parse("2026-06-30T10:15:30Z");
        store.save(new HistoryEntry(null, t, "Best customers?",
                List.of(new SqlWriter.Clarification("What makes a customer the best?", "Most orders")),
                HistoryEntry.Outcome.ANSWERED, "SELECT 1", List.of("Counted all orders"), 10, null));
        store.save(new HistoryEntry(null, t.plusSeconds(5), "Nonsense?", List.of(),
                HistoryEntry.Outcome.FAILED, null, List.of(), null, "Could not answer"));

        List<HistoryEntry> recent = store.recent(10);

        assertThat(recent).extracting(HistoryEntry::question).containsExactly("Nonsense?", "Best customers?");
        HistoryEntry answered = recent.get(1);
        assertThat(answered.askedAt()).isEqualTo(t);
        assertThat(answered.clarifications()).containsExactly(
                new SqlWriter.Clarification("What makes a customer the best?", "Most orders"));
        assertThat(answered.assumptions()).containsExactly("Counted all orders");
        assertThat(answered.rowCount()).isEqualTo(10);
        assertThat(recent.get(0).rowCount()).isNull();
        assertThat(recent.get(0).outcome()).isEqualTo(HistoryEntry.Outcome.FAILED);
        assertThat(store.recent(1)).hasSize(1);
    }

    @Test
    void historyIsKeptInTheFile(@TempDir Path dir) {
        new HistoryStore(dir.toString(), JSON).save(new HistoryEntry(null, Instant.now(), "Kept?", List.of(),
                HistoryEntry.Outcome.NEEDS_CLARIFICATION, null, List.of(), null, "Which year?"));

        assertThat(dir.resolve("history.mv.db")).exists();
        assertThat(new HistoryStore(dir.toString(), JSON).recent(5)).extracting(HistoryEntry::message)
                .containsExactly("Which year?");
    }
}
