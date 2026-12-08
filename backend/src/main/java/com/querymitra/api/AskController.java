package com.querymitra.api;

import com.querymitra.agent.SqlWriter;
import com.querymitra.demo.DemoLimiter;
import com.querymitra.demo.DemoSettings;
import com.querymitra.demo.Visitor;
import com.querymitra.history.HistoryRecorder;
import com.querymitra.history.HistoryStore;
import com.querymitra.service.AskEvent;
import com.querymitra.service.QuestionService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * POST /api/ask: answers a question and streams each step to the browser as Server-Sent Events.
 *
 * <p>The work runs on a virtual thread so the HTTP thread is free while the LLM thinks.
 */
@RestController
@RequestMapping("/api")
public class AskController {

    static final int MAX_QUESTION_LENGTH = 1000;
    static final int MAX_ANSWER_LENGTH = 500;
    private static final long STREAM_TIMEOUT_MS = 10 * 60 * 1000L;
    private static final Logger log = LoggerFactory.getLogger(AskController.class);

    private final QuestionService questions;
    private final HistoryStore history;
    private final DemoSettings demo;
    private final DemoLimiter limiter;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public AskController(QuestionService questions, HistoryStore history, DemoSettings demo, DemoLimiter limiter) {
        this.questions = questions;
        this.history = history;
        this.demo = demo;
        this.limiter = limiter;
    }

    /**
     * @param question       the user's question
     * @param clarifications earlier clarifying questions and the user's answers (empty at first).
     *                       The browser sends them back each time, so the server keeps no state.
     */
    public record AskRequest(String question, List<SqlWriter.Clarification> clarifications) {
    }

    @PostMapping(path = "/ask", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ask(@RequestBody AskRequest request, HttpServletRequest http) {
        String question = request.question() == null ? "" : request.question().strip();
        if (question.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please type a question.");
        }
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The question is too long (max " + MAX_QUESTION_LENGTH + " characters).");
        }

        List<SqlWriter.Clarification> clarifications =
                request.clarifications() == null ? List.of() : request.clarifications();
        if (clarifications.size() > QuestionService.MAX_CLARIFY_ROUNDS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Too many clarifications.");
        }
        for (SqlWriter.Clarification c : clarifications) {
            if (c == null || blank(c.question()) || blank(c.answer())
                    || c.question().length() > MAX_ANSWER_LENGTH || c.answer().length() > MAX_ANSWER_LENGTH) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Each clarification needs a question and an answer of at most " + MAX_ANSWER_LENGTH + " characters.");
            }
        }

        if (demo.enabled()) {
            // Public demo: every request counts, answers to clarifying questions too,
            // because each one costs AI calls.
            Visitor visitor = Visitor.of(http, demo);
            DemoLimiter.Decision decision = limiter.tryAsk(visitor.ip(), visitor.device());
            if (!decision.allowed()) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, decision.message());
            }
        }

        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        Consumer<AskEvent> toBrowser = event -> send(emitter, event);
        // Every event goes to the browser. On your own computer the recorder also saves the outcome
        // to history; the public demo keeps no history, so visitors never see each other's questions.
        Consumer<AskEvent> events = demo.enabled()
                ? toBrowser
                : new HistoryRecorder(history, question, clarifications, toBrowser);
        executor.submit(() -> {
            try {
                questions.ask(question, clarifications, events);
                emitter.complete();
            } catch (RuntimeException e) {
                log.error("Unexpected error while answering a question", e);
                events.accept(new AskEvent.Failure("Unexpected error: " + e.getMessage(), null));
                emitter.complete();
            }
        });
        return emitter;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static void send(SseEmitter emitter, AskEvent event) {
        try {
            emitter.send(SseEmitter.event().name(event.type()).data(event, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            // The browser went away (tab closed). Nothing to do.
            log.debug("Could not send event: {}", e.getMessage());
        }
    }
}
