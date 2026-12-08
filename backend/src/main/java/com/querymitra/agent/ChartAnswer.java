package com.querymitra.agent;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * What the Chart Agent returns.
 *
 * @param kind   CHART, or NUMBER / TABLE when a chart wouldn't help
 * @param reason one short sentence explaining the choice, shown to the user
 * @param spec   a Vega-Lite spec as JSON text, without data (empty unless kind is CHART)
 */
public record ChartAnswer(
        @JsonPropertyDescription("CHART if a chart helps understand the result, NUMBER if it is one important number, TABLE if a chart would not help.")
        Kind kind,
        @JsonPropertyDescription("One short sentence explaining the choice.")
        String reason,
        @JsonPropertyDescription("A Vega-Lite v6 spec as a JSON string with only mark, encoding and title. No data, no URLs, no transforms, no expressions. Empty string unless kind is CHART.")
        String spec) {

    public enum Kind { CHART, NUMBER, TABLE }
}
