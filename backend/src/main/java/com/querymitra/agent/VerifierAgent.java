package com.querymitra.agent;

import com.querymitra.config.AiSettings;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/**
 * The Verifier agent: a second model call that reviews the SQL against the question before it
 * runs: joins, filters, date ranges and double counting. It sees the question, the schema and the
 * SQL, never any rows.
 */
@Component
public class VerifierAgent implements Verifier {

    private final ChatClient chatClient;
    private final AiSettings ai;

    public VerifierAgent(ChatClient.Builder builder, AiSettings ai) {
        this.chatClient = builder.build();
        this.ai = ai;
    }

    @Override
    public Verdict verify(Request request) {
        Verdict verdict = LlmCall.entity(chatClient, ai, ai.sqlModel(),
                Prompts.verifierSystem(request.today()), Prompts.verifierUser(request), Verdict.class);
        if (verdict == null) {
            throw new IllegalStateException("The Verifier returned an empty answer.");
        }
        return verdict;
    }
}
