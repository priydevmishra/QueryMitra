package com.querymitra.config;

import java.time.LocalDate;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * LLM settings, read from .env. The base URL and key go to Spring AI's OpenAI-compatible client
 * (see application.yml); the key is repeated here only so startup can say clearly when it's missing.
 *
 * @param apiKey                 the xAI API key (XAI_API_KEY)
 * @param sqlModel               model for the SQL Writer and the Verifier (QM_SQL_MODEL)
 * @param chartModel             model for the Chart Agent (QM_CHART_MODEL)
 * @param today                  fixed "today" for the prompt, like 2026-06-30 (QM_TODAY); empty = real date
 * @param maxSchemaTables        send the whole schema if it has at most this many tables...
 * @param maxSchemaChars         ...and its text is at most this long; otherwise pick relevant tables
 * @param nativeStructuredOutput ask the API itself to follow our JSON schema (json_schema response format)
 * @param maxTokens              the most tokens one model reply may use, thinking included (QM_MAX_TOKENS).
 *                               Caps the cost of a call; some providers, like OpenRouter, also need it to
 *                               check that your credits are enough.
 */
@ConfigurationProperties("querymitra.ai")
public record AiSettings(
        String apiKey,
        String sqlModel,
        String chartModel,
        String today,
        int maxSchemaTables,
        int maxSchemaChars,
        boolean nativeStructuredOutput,
        int maxTokens) {

    public AiSettings {
        if (sqlModel == null || sqlModel.isBlank()) {
            throw new IllegalArgumentException("QM_SQL_MODEL is empty. Set a model name in .env.");
        }
        if (chartModel == null || chartModel.isBlank()) {
            throw new IllegalArgumentException("QM_CHART_MODEL is empty. Set a model name in .env.");
        }
        if (maxTokens < 500) {
            throw new IllegalArgumentException("QM_MAX_TOKENS must be at least 500, got " + maxTokens);
        }
        if (today != null && !today.isBlank()) {
            LocalDate.parse(today.trim()); // fail at startup, not mid-question, if QM_TODAY is wrong
        }
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** The date the prompt calls "today". */
    public LocalDate todayDate() {
        return today == null || today.isBlank() ? LocalDate.now() : LocalDate.parse(today.trim());
    }

    /** Never print the key. */
    @Override
    public String toString() {
        return "AiSettings[sqlModel=%s, chartModel=%s, today=%s, apiKey=%s]"
                .formatted(sqlModel, chartModel, today, hasApiKey() ? "(set)" : "(missing)");
    }
}
