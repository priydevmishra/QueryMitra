package com.querymitra.agent;

import com.querymitra.config.AiSettings;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/**
 * The Chart Agent: designs a Vega-Lite chart from column names, column kinds and the row count.
 * Uses the cheaper chart model (QM_CHART_MODEL). The browser adds the rows to the spec, so the
 * model never sees the data.
 */
@Component
public class ChartAgent implements ChartDesigner {

    private final ChatClient chatClient;
    private final AiSettings ai;

    public ChartAgent(ChatClient.Builder builder, AiSettings ai) {
        this.chatClient = builder.build();
        this.ai = ai;
    }

    @Override
    public ChartAnswer design(Request request) {
        ChartAnswer answer = LlmCall.entity(chatClient, ai, ai.chartModel(),
                Prompts.chartSystem(), Prompts.chartUser(request), ChartAnswer.class);
        if (answer == null || answer.kind() == null) {
            throw new IllegalStateException("The Chart Agent returned an empty answer.");
        }
        return answer;
    }
}
