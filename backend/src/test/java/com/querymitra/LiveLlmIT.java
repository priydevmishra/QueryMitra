package com.querymitra;

import static org.assertj.core.api.Assertions.assertThat;

import com.querymitra.agent.WriterAnswer;
import com.querymitra.agent.SqlWriter;
import com.querymitra.schema.SchemaPrompt;
import com.querymitra.schema.StartupCheck;
import com.querymitra.service.AskEvent;
import com.querymitra.service.QuestionService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Real calls to xAI. Runs only when an API key is available (XAI_API_KEY in the environment or
 * in the project's .env file), because it costs a little money. Proves that structured output
 * works through Spring AI's OpenAI-compatible client against the real API.
 */
@SpringBootTest
@EnabledIf("com.querymitra.LiveLlmIT#hasApiKey")
class LiveLlmIT {

    static boolean hasApiKey() {
        String env = System.getenv("XAI_API_KEY");
        if (env != null && !env.isBlank()) {
            return true;
        }
        try {
            Path dotEnv = Path.of("../.env");
            return Files.exists(dotEnv) && Files.readAllLines(dotEnv).stream()
                    .anyMatch(l -> l.startsWith("XAI_API_KEY=") && l.length() > "XAI_API_KEY=".length());
        } catch (IOException e) {
            return false;
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        // Database settings only: the key, base URL and models come from .env / the environment.
        registry.add("querymitra.db.host", SampleDatabase.MYSQL::getHost);
        registry.add("querymitra.db.port", () -> SampleDatabase.MYSQL.getMappedPort(3306));
        registry.add("querymitra.db.name", () -> "shop");
        registry.add("querymitra.db.user", () -> SampleDatabase.RO_USER);
        registry.add("querymitra.db.password", () -> SampleDatabase.RO_PASSWORD);
        registry.add("querymitra.db.ssl-mode", () -> "REQUIRED");
        registry.add("querymitra.db.ssl-ca", () -> "");
        registry.add("querymitra.ai.today", () -> "2026-06-30");
    }

    @Autowired
    SqlWriter writer;

    @Autowired
    QuestionService questions;

    @Autowired
    StartupCheck startup;

    @Test
    void structuredOutputComesBackAsARecord() {
        WriterAnswer answer = writer.write(new SqlWriter.Request("How many products are there?",
                SchemaPrompt.render(startup.schema().tables()), "", LocalDate.parse("2026-06-30"), List.of(), List.of()));
        assertThat(answer.kind()).isEqualTo(WriterAnswer.Kind.SQL);
        assertThat(answer.sql()).containsIgnoringCase("select").containsIgnoringCase("products");
        assertThat(answer.assumptions()).isNotNull();
    }

    @Test
    void asksWhenTheQuestionIsAmbiguous() {
        List<AskEvent> events = new ArrayList<>();
        questions.ask("Who are our best customers?", List.of(), events::add);
        assertThat(events.get(events.size() - 1)).as("events: %s", events).isInstanceOf(AskEvent.Clarification.class);
    }

    @Test
    void answersAQuestionCorrectly() throws Exception {
        long expected;
        try (Connection c = SampleDatabase.connect("root", SampleDatabase.ROOT_PASSWORD);
             ResultSet rs = c.createStatement().executeQuery(
                     "SELECT COUNT(*) FROM orders WHERE order_date >= '2026-05-01' AND order_date < '2026-06-01'")) {
            rs.next();
            expected = rs.getLong(1);
        }

        List<AskEvent> events = new ArrayList<>();
        questions.ask("How many orders were placed in May 2026?", List.of(), events::add);

        // The result comes before the chart event, so look for it instead of taking the last event.
        AskEvent.Result result = events.stream()
                .filter(AskEvent.Result.class::isInstance).map(AskEvent.Result.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("No result in events: " + events));
        assertThat(((Number) result.result().rows().get(0).get(0)).longValue()).isEqualTo(expected);
    }
}
