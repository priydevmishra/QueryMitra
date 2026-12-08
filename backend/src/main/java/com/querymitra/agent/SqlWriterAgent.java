package com.querymitra.agent;

import com.querymitra.config.AiSettings;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/**
 * The SQL Writer agent: one call to the LLM that returns a {@link WriterAnswer}, either SQL or a
 * clarifying question.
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
    public WriterAnswer write(Request request) {
        WriterAnswer answer = LlmCall.entity(chatClient, ai, ai.sqlModel(),
                Prompts.sqlWriterSystem(request.today()), Prompts.sqlWriterUser(request), WriterAnswer.class);
        if (answer == null || answer.kind() == null) {
            throw new IllegalStateException("The SQL Writer returned an empty answer.");
        }
        return answer;
    }
}
