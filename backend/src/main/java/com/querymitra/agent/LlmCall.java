package com.querymitra.agent;

import com.querymitra.config.AiSettings;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;

/** The one way our agents call the model: system + user text in, a Java record out. */
final class LlmCall {

    private LlmCall() {
    }

    static <T> T entity(ChatClient chatClient, AiSettings ai, String model, String system, String user, Class<T> type) {
        return chatClient.prompt()
                .system(system)
                .user(user)
                .options(OpenAiChatOptions.builder().model(model).maxTokens(ai.maxTokens()))
                .call()
                .entity(type, spec -> {
                    if (ai.nativeStructuredOutput()) {
                        spec.useProviderStructuredOutput(); // send our JSON schema as response_format
                    }
                    spec.validateSchema(); // check the reply against the schema, ask again if it doesn't match
                });
    }
}
