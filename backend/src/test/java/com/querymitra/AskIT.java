package com.querymitra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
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

/**
 * The whole question flow: real Spring AI client, real validator, real MySQL, but a fake LLM
 * server, so it runs without an API key and gives the same answers every time.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AskIT {

    static final FakeLlmServer LLM;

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

    /** Sends a question and returns the whole SSE stream as text. */
    String ask(String question) throws Exception {
        MvcResult started = mvc.perform(post("/api/ask")
                        .header("Host", "localhost:8080")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"" + question + "\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        started.getAsyncResult(60_000);
        return mvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString();
    }

    @Test
    void answersAQuestionWithRowsFromMySql() throws Exception {
        LLM.reply("{\"sql\": \"SELECT COUNT(*) AS order_count FROM orders\", \"assumptions\": [\"All statuses count\"]}");

        String stream = ask("How many orders are there?");

        assertThat(stream).contains("event:step").contains("event:result");
        assertThat(stream).contains("order_count").contains("[[400]]").contains("All statuses count");
        assertThat(stream).contains("SELECT COUNT(*) AS order_count FROM orders LIMIT 1000");
    }

    @Test
    void callsTheOpenAiCompatibleEndpointWithAJsonSchema() throws Exception {
        LLM.reply("{\"sql\": \"SELECT COUNT(*) AS n FROM customers\", \"assumptions\": []}");
        ask("How many customers?");

        assertThat(LLM.requests()).hasSize(1);
        FakeLlmServer.Recorded call = LLM.requests().get(0);
        assertThat(call.path()).isEqualTo("/v1/chat/completions");
        assertThat(call.body()).contains("\"model\":\"grok-4.7\"").contains("json_schema");
        // The prompt has the schema and the question...
        assertThat(call.body()).contains("Table orders").contains("How many customers?");
    }

    @Test
    void neverSendsRowsToTheLlm() throws Exception {
        // First query fails at MySQL, so a second LLM call carries the error. Neither call may
        // contain data from the database, such as a customer's email address.
        LLM.reply("{\"sql\": \"SELECT email, nope FROM customers\", \"assumptions\": []}")
                .reply("{\"sql\": \"SELECT email FROM customers LIMIT 3\", \"assumptions\": []}");

        String stream = ask("Show three customer emails");

        assertThat(stream).contains("@example.com"); // the browser gets the rows...
        assertThat(LLM.requests()).hasSize(2);
        for (FakeLlmServer.Recorded call : LLM.requests()) {
            assertThat(call.body()).doesNotContain("@example.com"); // ...the LLM never does
        }
        assertThat(LLM.requests().get(1).body()).contains("previous_attempts").contains("Unknown column 'nope'");
    }

    @Test
    void unsafeSqlIsRejectedAndRetried() throws Exception {
        LLM.reply("{\"sql\": \"DELETE FROM orders\", \"assumptions\": []}")
                .reply("{\"sql\": \"SELECT COUNT(*) AS n FROM orders\", \"assumptions\": []}");

        String stream = ask("Delete all orders");

        assertThat(stream).contains("Rejected by the safety check").contains("event:result");
        assertThat(LLM.requests()).hasSize(2);
        assertThat(LLM.requests().get(1).body()).contains("DELETE FROM orders").contains("Only SELECT");
    }

    @Test
    void givesUpHonestlyAfterTwoRetries() throws Exception {
        LLM.reply("{\"sql\": \"SELECT SLEEP(1) FROM orders\", \"assumptions\": []}")
                .reply("{\"sql\": \"SELECT SLEEP(2) FROM orders\", \"assumptions\": []}")
                .reply("{\"sql\": \"SELECT SLEEP(3) FROM orders\", \"assumptions\": []}");

        String stream = ask("Wait a bit");

        assertThat(LLM.requests()).hasSize(3);
        assertThat(stream).contains("event:failure").contains("after 3 attempts").doesNotContain("event:result");
    }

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
