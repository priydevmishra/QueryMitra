package com.querymitra.api;

import com.querymitra.service.AskEvent;
import com.querymitra.service.QuestionService;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
    private static final long STREAM_TIMEOUT_MS = 10 * 60 * 1000L;
    private static final Logger log = LoggerFactory.getLogger(AskController.class);

    private final QuestionService questions;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public AskController(QuestionService questions) {
        this.questions = questions;
    }

    public record AskRequest(String question) {
    }

    @PostMapping(path = "/ask", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ask(@RequestBody AskRequest request) {
        String question = request.question() == null ? "" : request.question().strip();
        if (question.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please type a question.");
        }
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The question is too long (max " + MAX_QUESTION_LENGTH + " characters).");
        }

        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        executor.submit(() -> {
            try {
                questions.ask(question, event -> send(emitter, event));
                emitter.complete();
            } catch (RuntimeException e) {
                log.error("Unexpected error while answering a question", e);
                send(emitter, new AskEvent.Failure("Unexpected error: " + e.getMessage(), null));
                emitter.complete();
            }
        });
        return emitter;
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
