package com.querymitra.agent;

import com.querymitra.config.AiSettings;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

/**
 * The SQL Writer agent: one call to the LLM that returns a {@link SqlDraft}.
 *
 * <p>A plain class, no agent framework: build the prompt, call the model, get a Java record back.
 * Spring AI turns the record into a JSON schema and, with native structured output on, sends it
 * as the API's {@code response_format}, so the model must answer in exactly that shape.
 */
@Component
public class SqlWriterAgent implements SqlWriter {

    private final ChatClient chatClient;
    private final AiSettings ai;

    public SqlWriterAgent(ChatClient.Builder builder, AiSettings ai) {
        this.chatClient = builder.build();
        this.ai = ai;
    }

    @Override
    public SqlDraft write(Request request) {
        SqlDraft draft = chatClient.prompt()
                .system(Prompts.sqlWriterSystem(request.today()))
                .user(Prompts.sqlWriterUser(request))
                .options(OpenAiChatOptions.builder().model(ai.sqlModel()))
                .call()
                .entity(SqlDraft.class, spec -> {
                    if (ai.nativeStructuredOutput()) {
                        spec.useProviderStructuredOutput();
                    }
                    spec.validateSchema();
                });
        if (draft == null || draft.sql() == null || draft.sql().isBlank()) {
            throw new IllegalStateException("The SQL Writer returned no SQL.");
        }
        return draft;
    }
}
