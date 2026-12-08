package com.querymitra;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.querymitra.schema.StartupFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Starts the whole app against the sample database. */
@SpringBootTest
@AutoConfigureMockMvc
class AppIT {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        TestProperties.sampleDatabase(registry, TestProperties.NO_LLM);
    }

    @Autowired
    MockMvc mvc;

    @Test
    void statusShowsTheConnectionWithoutThePassword() throws Exception {
        mvc.perform(get("/api/status").header("Host", "localhost:8080"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.database").value("shop"))
                .andExpect(jsonPath("$.user").value("querymitra_ro"))
                .andExpect(jsonPath("$.sslMode").value("REQUIRED"))
                .andExpect(jsonPath("$.tlsWarning").value(true))
                .andExpect(jsonPath("$.tableCount").value(5))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(SampleDatabase.RO_PASSWORD))));
    }

    @Test
    void schemaEndpointListsTables() throws Exception {
        mvc.perform(get("/api/schema").header("Host", "127.0.0.1:8080"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tables.length()").value(5))
                .andExpect(jsonPath("$.tables[0].name").value("customers"));
    }

    @Test
    void foreignHostIsRejected() throws Exception {
        // DNS rebinding: evil.example points at 127.0.0.1, but the Host header gives it away.
        mvc.perform(get("/api/status").header("Host", "evil.example:8080"))
                .andExpect(status().isForbidden());
    }

    @Test
    void foreignOriginIsRejected() throws Exception {
        mvc.perform(get("/api/status").header("Host", "localhost:8080").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownOriginIsAllowed() throws Exception {
        mvc.perform(get("/api/status").header("Host", "localhost:8080").header("Origin", "http://localhost:8080"))
                .andExpect(status().isOk());
    }

    @Test
    void refusesToStartWithoutAnApiKey() {
        String[] args = {"--server.port=0", "--querymitra.ai.api-key=", "--querymitra.db.host=127.0.0.1",
                "--querymitra.db.name=shop", "--querymitra.db.user=u", "--querymitra.db.password=p"};
        assertThatThrownBy(() -> new SpringApplicationBuilder(QueryMitraApplication.class).run(args))
                .isInstanceOf(StartupFailedException.class)
                .hasMessageContaining("XAI_API_KEY");
    }

    @Test
    void refusesToStartAsRoot() {
        // Command-line style arguments, so they win over application.yml.
        String[] args = {
                "--server.port=0",
                "--querymitra.db.host=" + SampleDatabase.MYSQL.getHost(),
                "--querymitra.db.port=" + SampleDatabase.MYSQL.getMappedPort(3306),
                "--querymitra.db.name=shop",
                "--querymitra.db.user=root",
                "--querymitra.db.password=" + SampleDatabase.ROOT_PASSWORD,
                "--querymitra.db.ssl-mode=REQUIRED",
                "--querymitra.db.ssl-ca=",
                "--querymitra.ai.api-key=test-key"};
        assertThatThrownBy(() -> new SpringApplicationBuilder(QueryMitraApplication.class).run(args))
                .isInstanceOf(StartupFailedException.class)
                .hasMessageContaining("not read-only");
    }
}
