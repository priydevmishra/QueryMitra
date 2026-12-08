package com.querymitra;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.test.context.DynamicPropertyRegistry;

/** Settings shared by the tests that start the whole app. */
public final class TestProperties {

    private TestProperties() {
    }

    /** No LLM server listens here, so a test can never call the real API by accident. */
    public static final String NO_LLM = "http://127.0.0.1:9/v1";

    /** A fresh folder for the history database, so tests never touch your real history. */
    static final Path HISTORY_DIR = createTempDir();

    private static Path createTempDir() {
        try {
            return Files.createTempDirectory("qm-history-test");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Connect to the sample database as the read-only user, with a dummy AI key and the given LLM URL. */
    public static void sampleDatabase(DynamicPropertyRegistry registry, String llmBaseUrl) {
        registry.add("querymitra.db.host", SampleDatabase.MYSQL::getHost);
        registry.add("querymitra.db.port", () -> SampleDatabase.MYSQL.getMappedPort(3306));
        registry.add("querymitra.db.name", () -> "shop");
        registry.add("querymitra.db.user", () -> SampleDatabase.RO_USER);
        registry.add("querymitra.db.password", () -> SampleDatabase.RO_PASSWORD);
        registry.add("querymitra.db.ssl-mode", () -> "REQUIRED");
        registry.add("querymitra.db.ssl-ca", () -> "");
        registry.add("querymitra.ai.api-key", () -> "test-key");
        registry.add("spring.ai.openai.api-key", () -> "test-key");
        registry.add("spring.ai.openai.base-url", () -> llmBaseUrl);
        registry.add("querymitra.ai.today", () -> "2026-06-30");
        // Fixed AI settings, so the tests don't depend on what you put in your own .env.
        registry.add("querymitra.ai.sql-model", () -> "grok-4.7");
        registry.add("querymitra.ai.chart-model", () -> "grok-4.3");
        registry.add("querymitra.ai.max-tokens", () -> "8000");
        registry.add("querymitra.ai.native-structured-output", () -> "true");
        registry.add("querymitra.history-dir", () -> HISTORY_DIR.toString());
        // Not the public demo, and only the local hosts, whatever your .env says.
        registry.add("querymitra.demo.enabled", () -> "false");
        registry.add("querymitra.allowed-hosts", () -> "localhost:8080,127.0.0.1:8080");
        registry.add("querymitra.allowed-origins", () -> "");
        registry.add("querymitra.glossary-file", () -> "src/test/resources/test-glossary.txt");
    }
}
