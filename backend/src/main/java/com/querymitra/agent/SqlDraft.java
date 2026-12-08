package com.querymitra.agent;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/**
 * What the SQL Writer agent returns (structured output: the model must answer in this shape).
 *
 * @param sql         one MySQL SELECT query
 * @param assumptions plain-English assumptions the query makes, shown to the user
 */
public record SqlDraft(
        @JsonPropertyDescription("One MySQL SELECT query that answers the question.")
        String sql,
        @JsonPropertyDescription("Every assumption the query makes, in plain English, for example the date range or which order statuses count.")
        List<String> assumptions) {
}
