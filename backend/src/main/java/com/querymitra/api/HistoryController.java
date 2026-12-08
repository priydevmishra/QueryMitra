package com.querymitra.api;

import com.querymitra.history.HistoryEntry;
import com.querymitra.history.HistoryStore;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/history: the last 50 questions, newest first. */
@RestController
@RequestMapping("/api")
public class HistoryController {

    static final int LIMIT = 50;

    private final HistoryStore history;

    public HistoryController(HistoryStore history) {
        this.history = history;
    }

    @GetMapping("/history")
    public List<HistoryEntry> recent() {
        return history.recent(LIMIT);
    }
}
