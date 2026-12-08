package com.querymitra.api;

import com.querymitra.demo.DemoSettings;
import com.querymitra.history.HistoryEntry;
import com.querymitra.history.HistoryStore;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/history: the last 50 questions, newest first. Always empty in the public demo. */
@RestController
@RequestMapping("/api")
public class HistoryController {

    static final int LIMIT = 50;

    private final HistoryStore history;
    private final DemoSettings demo;

    public HistoryController(HistoryStore history, DemoSettings demo) {
        this.history = history;
        this.demo = demo;
    }

    @GetMapping("/history")
    public List<HistoryEntry> recent() {
        // History is shared by everyone who uses this server, so the public demo shows none.
        return demo.enabled() ? List.of() : history.recent(LIMIT);
    }
}
