package com.querymitra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

/**
 * The whole question flow: real Spring AI client, real validator, real MySQL, but a fake LLM
 * server, so it runs without an API key and gives the same answers every time.
 * The fake answers in order: SQL Writer, then Verifier, then SQL Writer again on a retry, and so on.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AskIT {

    static final FakeLlmServer LLM;
    static final ObjectMapper JSON = new ObjectMapper();

    static {
        try {
            LLM = new FakeLlmServer();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestProperties.sampleDatabase(registry, LLM.baseUrl());
    }

    @AfterAll
    static void stop() {
        LLM.close();
    }

    @Autowired
    MockMvc mvc;

    @BeforeEach
    void reset() {
        LLM.reset();
    }

    // ---- What the fake model says ---------------------------------------------------------

    static String sql(String sql) {
        return JSON.writeValueAsString(Map.of("kind", "SQL", "sql", sql, "assumptions", List.of("All statuses count"),
                "clarifyQuestion", "", "options", List.of()));
    }

    static String clarify(String question, List<Map<String, Object>> options) {
        return JSON.writeValueAsString(Map.of("kind", "CLARIFY", "sql", "", "assumptions", List.of(),
                "clarifyQuestion", question, "options", options));
    }

    static Map<String, Object> option(String label, String meaning, String... uses) {
        return Map.of("label", label, "meaning", meaning, "uses", List.of(uses));
    }

    static String verdictOk() {
        return "{\"ok\": true, \"problems\": []}";
    }

    static String verdictBad(String problem) {
        return JSON.writeValueAsString(Map.of("ok", false, "problems", List.of(problem)));
    }

    static String chart(String kind, String spec) {
        return JSON.writeValueAsString(Map.of("kind", kind, "reason", "Because", "spec", spec));
    }

    // ---- Sending a question ----------------------------------------------------------------

    String ask(String question) throws Exception {
        return ask(question, List.of());
    }

    /** Sends a question (with earlier clarification answers) and returns the whole SSE stream as text. */
    String ask(String question, List<Map<String, String>> clarifications) throws Exception {
        String body = JSON.writeValueAsString(Map.of("question", question, "clarifications", clarifications));
        MvcResult started = mvc.perform(post("/api/ask")
                        .header("Host", "localhost:8080")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(request().asyncStarted())
                .andReturn();
        started.getAsyncResult(60_000);
        return mvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString();
    }

    // ---- Phase 2: question to result -------------------------------------------------------

    @Test
    void answersAQuestionWithRowsFromMySql() throws Exception {
        LLM.reply(sql("SELECT COUNT(*) AS order_count FROM orders")).reply(verdictOk());

        String stream = ask("How many orders are there?");

        assertThat(stream).contains("event:step").contains("event:result");
        assertThat(stream).contains("order_count").contains("[[400]]").contains("All statuses count");
        assertThat(stream).contains("SELECT COUNT(*) AS order_count FROM orders LIMIT 1000");
        assertThat(stream).contains("Verifying the logic");
    }

    @Test
    void callsTheOpenAiCompatibleEndpointWithAJsonSchema() throws Exception {
        LLM.reply(sql("SELECT COUNT(*) AS n FROM customers")).reply(verdictOk());
        ask("How many customers?");

        assertThat(LLM.requests()).hasSize(2);
        FakeLlmServer.Recorded writerCall = LLM.requests().get(0);
        assertThat(writerCall.path()).isEqualTo("/v1/chat/completions");
        assertThat(writerCall.body()).contains("\"model\":\"grok-4.7\"").contains("json_schema");
        assertThat(writerCall.body()).contains("Table orders").contains("How many customers?");
        // The verifier sees the validated SQL.
        assertThat(LLM.requests().get(1).body()).contains("Verifier").contains("SELECT COUNT(*) AS n FROM customers LIMIT 1000");
    }

    @Test
    void neverSendsRowsToTheLlm() throws Exception {
        // First query fails at MySQL, so more LLM calls follow. None may contain data from the
        // database, such as a customer's email address.
        LLM.reply(sql("SELECT email, nope FROM customers")).reply(verdictOk())
                .reply(sql("SELECT email FROM customers LIMIT 3")).reply(verdictOk())
                .reply(chart("TABLE", ""));

        String stream = ask("Show three customer emails");

        assertThat(stream).contains("@example.com"); // the browser gets the rows...
        assertThat(LLM.requests()).hasSize(5); // writer, verifier, writer, verifier, chart
        for (FakeLlmServer.Recorded call : LLM.requests()) {
            assertThat(call.body()).doesNotContain("@example.com"); // ...the LLM never does
        }
        assertThat(LLM.requests().get(2).body()).contains("previous_attempts").contains("Unknown column 'nope'");
    }

    @Test
    void unsafeSqlIsRejectedAndRetried() throws Exception {
        LLM.reply(sql("DELETE FROM orders"))
                .reply(sql("SELECT COUNT(*) AS n FROM orders")).reply(verdictOk());

        String stream = ask("Delete all orders");

        assertThat(stream).contains("Rejected by the safety check").contains("event:result");
        assertThat(LLM.requests()).hasSize(3); // the unsafe SQL never reached the verifier
        assertThat(LLM.requests().get(1).body()).contains("DELETE FROM orders").contains("Only SELECT");
    }

    @Test
    void givesUpHonestlyAfterTwoRetries() throws Exception {
        LLM.reply(sql("SELECT SLEEP(1) FROM orders"))
                .reply(sql("SELECT SLEEP(2) FROM orders"))
                .reply(sql("SELECT SLEEP(3) FROM orders"));

        String stream = ask("Wait a bit");

        assertThat(LLM.requests()).hasSize(3);
        assertThat(stream).contains("event:failure").contains("after 3 attempts").doesNotContain("event:result");
    }

    // ---- Phase 3: Verifier -----------------------------------------------------------------

    @Test
    void verifierProblemsGoBackToTheWriter() throws Exception {
        LLM.reply(sql("SELECT COUNT(*) AS n FROM orders"))
                .reply(verdictBad("Cancelled orders are counted, but the question says completed orders."))
                .reply(sql("SELECT COUNT(*) AS n FROM orders WHERE status = 'delivered'")).reply(verdictOk());

        String stream = ask("How many completed orders?");

        assertThat(stream).contains("The verifier found problems").contains("event:result");
        assertThat(LLM.requests()).hasSize(4);
        assertThat(LLM.requests().get(2).body()).contains("Cancelled orders are counted");
    }

    // ---- Phase 3: Clarification ------------------------------------------------------------

    @Test
    void unclearQuestionGetsOptionsAndNothingRuns() throws Exception {
        LLM.reply(clarify("What makes a customer the best?", List.of(
                option("Most revenue", "Highest total of quantity x unit price", "orders.quantity", "orders.unit_price"),
                option("Most orders", "Highest number of orders", "orders"))));

        String stream = ask("Who are our best customers?");

        assertThat(stream).contains("event:clarification").contains("What makes a customer the best?")
                .contains("Most revenue").contains("Most orders");
        assertThat(stream).doesNotContain("event:result").doesNotContain("Running query");
        assertThat(LLM.requests()).hasSize(1);
    }

    @Test
    void theAnswerComesBackInTheNextRequest() throws Exception {
        LLM.reply(sql("SELECT customer_id, COUNT(*) AS orders FROM orders GROUP BY customer_id "
                + "ORDER BY orders DESC LIMIT 5")).reply(verdictOk());

        String stream = ask("Who are our best customers?",
                List.of(Map.of("question", "What makes a customer the best?", "answer", "Most orders")));

        assertThat(stream).contains("event:result");
        assertThat(LLM.requests().get(0).body()).contains("The user has answered").contains("Most orders");
        assertThat(LLM.requests().get(1).body()).contains("Most orders"); // the verifier checks it too
    }

    @Test
    void optionsTheDataCantSupportAreRejected() throws Exception {
        LLM.reply(clarify("Best how?", List.of(
                        option("Most profit", "Uses profit margin", "orders.profit_margin"),
                        option("Most orders", "Number of orders", "orders"))))
                .reply(sql("SELECT COUNT(*) AS n FROM orders")).reply(verdictOk());

        String stream = ask("Best customers?");

        assertThat(stream).doesNotContain("event:clarification").contains("event:result");
        assertThat(LLM.requests().get(1).body()).contains("Invalid clarifying question").contains("profit_margin");
    }

    @Test
    void neverMoreThanTwoClarificationRounds() throws Exception {
        LLM.reply(clarify("Which period?", List.of(option("2025", "Year 2025", "orders"), option("2026", "Year 2026", "orders"))));

        String stream = ask("Best customers?", List.of(
                Map.of("question", "Best how?", "answer", "Most orders"),
                Map.of("question", "Which customers?", "answer", "All of them")));

        assertThat(stream).contains("event:failure").contains("still unclear").doesNotContain("event:clarification");
    }

    // ---- Phase 4: Charts -------------------------------------------------------------------

    static final String BAR = "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"status\",\"type\":\"nominal\"},"
            + "\"y\":{\"field\":\"n\",\"type\":\"quantitative\"}}}";

    @Test
    void chartAgentSeesOnlyColumnsAndRowCount() throws Exception {
        LLM.reply(sql("SELECT status, COUNT(*) AS n FROM orders GROUP BY status")).reply(verdictOk())
                .reply(chart("CHART", BAR));

        String stream = ask("Orders per status");

        assertThat(stream).contains("event:chart").contains("\"kind\":\"CHART\"").contains("\"mark\":\"bar\"");
        String chartCall = LLM.requests().get(2).body();
        assertThat(chartCall).contains("\"model\":\"grok-4.3\"").contains("status (TEXT)").contains("n (NUMBER)")
                .contains("Row count: 5");
        assertThat(chartCall).doesNotContain("delivered").doesNotContain("shipped"); // no values
    }

    @Test
    void unsafeChartFallsBackToTheTable() throws Exception {
        String stealing = "{\"data\":{\"url\":\"https://evil.example/x.json\"},\"mark\":\"bar\","
                + "\"encoding\":{\"x\":{\"field\":\"status\",\"type\":\"nominal\"}}}";
        LLM.reply(sql("SELECT status, COUNT(*) AS n FROM orders GROUP BY status")).reply(verdictOk())
                .reply(chart("CHART", stealing)).reply(chart("CHART", stealing));

        String stream = ask("Orders per status");

        assertThat(stream).contains("event:result").contains("\"kind\":\"TABLE\"").doesNotContain("evil.example\"}");
        assertThat(LLM.requests().get(3).body()).contains("previous spec was rejected");
    }

    @Test
    void singleValueIsShownAsANumberWithoutAskingTheModel() throws Exception {
        LLM.reply(sql("SELECT COUNT(*) AS n FROM orders")).reply(verdictOk());

        String stream = ask("How many orders?");

        assertThat(stream).contains("\"kind\":\"NUMBER\"");
        assertThat(LLM.requests()).hasSize(2); // no chart call
    }

    @Test
    void everyCallHasATokenLimit() throws Exception {
        LLM.reply(sql("SELECT COUNT(*) AS n FROM orders")).reply(verdictOk());

        ask("How many orders?");

        // Without a limit, providers like OpenRouter reserve the model's maximum and may refuse the call.
        LLM.requests().forEach(call -> assertThat(call.body()).containsPattern("\"max_(completion_)?tokens\":8000"));
    }

    // ---- Phase 5: Glossary and history ------------------------------------------------------

    @Test
    void glossaryGoesToWriterAndVerifierAsData() throws Exception {
        LLM.reply(sql("SELECT COUNT(*) AS n FROM orders")).reply(verdictOk());

        ask("Total revenue?");

        for (int i = 0; i < 2; i++) {
            assertThat(LLM.requests().get(i).body()).contains("<glossary>")
                    .contains("- revenue: SUM(orders.quantity * orders.unit_price - orders.discount)");
        }
    }

    @Test
    void eachQuestionIsSavedToHistoryWithoutRows() throws Exception {
        LLM.reply(sql("SELECT email FROM customers ORDER BY customer_id LIMIT 2")).reply(verdictOk())
                .reply(chart("TABLE", ""));
        ask("History test: two emails");

        String history = mvc.perform(get("/api/history").header("Host", "localhost:8080"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(history).contains("\"question\":\"History test: two emails\"").contains("\"outcome\":\"ANSWERED\"")
                .contains("\"rowCount\":2").contains("SELECT email FROM customers");
        assertThat(history).doesNotContain("@example.com"); // the rows themselves are not saved
    }

    @Test
    void clarificationsAndFailuresAreSavedToo() throws Exception {
        LLM.reply(clarify("Which year?", List.of(option("2025", "Orders in 2025", "orders"),
                option("2026", "Orders in 2026", "orders"))));
        ask("History test: orders that year");

        String history = mvc.perform(get("/api/history").header("Host", "localhost:8080"))
                .andReturn().getResponse().getContentAsString();
        assertThat(history).contains("\"outcome\":\"NEEDS_CLARIFICATION\"").contains("Which year?");
    }

    @Test
    void glossaryIsShownToTheUi() throws Exception {
        String glossary = mvc.perform(get("/api/glossary").header("Host", "localhost:8080"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(glossary).contains("\"name\":\"revenue\"");
    }

    // ---- Request checks --------------------------------------------------------------------

    @Test
    void emptyQuestionIsABadRequest() throws Exception {
        mvc.perform(post("/api/ask").header("Host", "localhost:8080")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\": \"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anotherWebsiteCannotAsk() throws Exception {
        mvc.perform(post("/api/ask").header("Host", "localhost:8080").header("Origin", "https://evil.example")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\": \"hi\"}"))
                .andExpect(status().isForbidden());
    }
}
