package com.querymitra.demo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.querymitra.TestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The app as a public demo: API on Render, UI on Vercel, a few questions per visitor. */
@SpringBootTest
@AutoConfigureMockMvc
class DemoModeIT {

    static final String HOST = "querymitra-api.onrender.com";
    static final String UI = "https://querymitra.vercel.app";

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        TestProperties.sampleDatabase(registry, TestProperties.NO_LLM);
        registry.add("querymitra.demo.enabled", () -> "true");
        registry.add("querymitra.demo.questions-per-client", () -> "2");
        registry.add("querymitra.demo.client-ip-header", () -> "CF-Connecting-IP");
        registry.add("querymitra.allowed-hosts", () -> HOST);
        registry.add("querymitra.allowed-origins", () -> UI + "/");
    }

    @Autowired
    MockMvc mvc;

    static MockHttpServletRequestBuilder fromUi(MockHttpServletRequestBuilder request) {
        return request.header("Host", HOST).header("Origin", UI);
    }

    @Test
    void answersTheBrowsersCorsCheckForTheUiSite() throws Exception {
        mvc.perform(fromUi(options("/api/ask"))
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-qm-device"))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Access-Control-Allow-Origin", UI))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsString("X-QM-Device")));
    }

    @Test
    void uiSiteMayReadAnswers() throws Exception {
        mvc.perform(fromUi(get("/api/schema")))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", UI));
    }

    @Test
    void otherSitesAreStillRejected() throws Exception {
        mvc.perform(get("/api/schema").header("Host", HOST).header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
        mvc.perform(options("/api/ask").header("Host", HOST).header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownHttpsOriginIsAllowed() throws Exception {
        // When the UI is served by the same Render service.
        mvc.perform(get("/api/schema").header("Host", HOST).header("Origin", "https://" + HOST))
                .andExpect(status().isOk());
    }

    @Test
    void statusHidesWhereTheDatabaseIs() throws Exception {
        mvc.perform(fromUi(get("/api/status")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.database").value("shop"))
                .andExpect(jsonPath("$.host").doesNotExist())
                .andExpect(jsonPath("$.user").doesNotExist());
    }

    @Test
    void historyIsNotShared() throws Exception {
        mvc.perform(fromUi(get("/api/history")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void eachVisitorGetsTwoQuestions() throws Exception {
        String ip = "203.0.113.7";
        mvc.perform(fromUi(get("/api/demo")).header("CF-Connecting-IP", ip))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.questionsPerClient").value(2))
                .andExpect(jsonPath("$.remaining").value(2));

        for (int i = 0; i < 2; i++) {
            mvc.perform(ask(ip)).andExpect(status().isOk());
        }
        mvc.perform(ask(ip))
                .andExpect(status().isTooManyRequests())
                .andExpect(status().reason(org.hamcrest.Matchers.containsString("2 demo questions")));
        mvc.perform(fromUi(get("/api/demo")).header("CF-Connecting-IP", ip))
                .andExpect(jsonPath("$.remaining").value(0));

        // Another visitor still can ask.
        mvc.perform(ask("198.51.100.9")).andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder ask(String ip) {
        return fromUi(post("/api/ask"))
                .header("CF-Connecting-IP", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"How many customers are there?\"}");
    }
}
