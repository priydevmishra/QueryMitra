package com.querymitra;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * A tiny stand-in for the xAI API (OpenAI-compatible Chat Completions), so tests can run the
 * real Spring AI client without an API key or internet. It records every request it gets and
 * answers with the JSON contents queued by the test.
 */
public final class FakeLlmServer implements AutoCloseable {

    /** One recorded request: the URL path and the JSON body. */
    public record Recorded(String path, String body) {
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpServer server;
    private final ConcurrentLinkedQueue<String> replies = new ConcurrentLinkedQueue<>();
    private final List<Recorded> requests = new CopyOnWriteArrayList<>();

    public FakeLlmServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(new Recorded(exchange.getRequestURI().getPath(), body));
            String content = replies.poll();
            if (content == null) {
                content = "{}";
            }
            ObjectNode reply = JSON.createObjectNode();
            reply.put("id", "fake-1").put("object", "chat.completion").put("created", 1).put("model", "fake");
            ObjectNode choice = reply.putArray("choices").addObject();
            choice.put("index", 0).put("finish_reason", "stop");
            choice.putObject("message").put("role", "assistant").put("content", content);
            reply.putObject("usage").put("prompt_tokens", 1).put("completion_tokens", 1).put("total_tokens", 2);
            byte[] bytes = JSON.writeValueAsBytes(reply);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    /** Queue the next answer: the JSON text the "model" returns as its message content. */
    public FakeLlmServer reply(String jsonContent) {
        replies.add(jsonContent);
        return this;
    }

    /** Base URL to put in spring.ai.openai.base-url, including /v1 like the real xAI URL. */
    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    public List<Recorded> requests() {
        return requests;
    }

    public void reset() {
        replies.clear();
        requests.clear();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
