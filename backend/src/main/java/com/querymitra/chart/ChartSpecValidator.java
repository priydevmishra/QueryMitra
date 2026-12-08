package com.querymitra.chart;

import com.querymitra.sql.QueryResult;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Checks a Vega-Lite spec from the Chart Agent before it goes to the browser.
 *
 * <p>Vega-Lite can load data from URLs and run small expressions. We allow neither: the spec may
 * only contain a mark, encodings and a title, every key is checked against an allowlist, every
 * field must be one of the result's columns, and no string may look like a URL. The browser then
 * adds the rows itself. Anything we don't recognise is rejected (fail safe).
 */
public final class ChartSpecValidator {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final Set<String> TOP_LEVEL = Set.of("mark", "encoding", "title", "description", "$schema");
    private static final Set<String> MARKS = Set.of("bar", "line", "area", "point", "circle", "square", "tick", "arc", "rect");
    private static final Set<String> MARK_KEYS = Set.of("type", "tooltip", "point", "interpolate", "innerRadius");
    private static final Set<String> CHANNELS = Set.of("x", "y", "color", "theta", "size", "opacity", "tooltip", "xOffset");
    private static final Set<String> CHANNEL_KEYS = Set.of(
            "field", "type", "aggregate", "timeUnit", "sort", "stack", "bin", "title", "axis", "legend", "scale");
    private static final Set<String> TYPES = Set.of("quantitative", "temporal", "nominal", "ordinal");
    private static final Set<String> AGGREGATES = Set.of("sum", "mean", "average", "median", "min", "max", "count");
    private static final Set<String> TIME_UNITS = Set.of(
            "year", "quarter", "month", "week", "day", "date", "yearmonth", "yearquarter", "yearweek", "yearmonthdate");
    private static final Map<String, Set<String>> SUB_OBJECT_KEYS = Map.of(
            "axis", Set.of("title", "format", "labelAngle", "grid", "tickCount"),
            "legend", Set.of("title", "orient"),
            "scale", Set.of("type", "zero", "nice"),
            "bin", Set.of("maxbins"));
    private static final Set<String> SORT_VALUES = Set.of("ascending", "descending", "x", "y", "-x", "-y", "color", "-color");

    private ChartSpecValidator() {
    }

    /** Returns the cleaned spec (without $schema), or throws {@link InvalidChartException}. */
    public static ObjectNode validate(String specJson, List<QueryResult.ColumnInfo> columns) {
        JsonNode root;
        try {
            root = JSON.readTree(specJson);
        } catch (JacksonException e) {
            throw new InvalidChartException("The spec is not valid JSON.");
        }
        if (root == null || !root.isObject()) {
            throw new InvalidChartException("The spec must be a JSON object.");
        }
        checkNoUrls(root);
        Set<String> fields = columns.stream().map(QueryResult.ColumnInfo::name).collect(Collectors.toSet());

        for (Map.Entry<String, JsonNode> e : root.properties()) {
            if (!TOP_LEVEL.contains(e.getKey())) {
                throw new InvalidChartException("Key '" + e.getKey() + "' is not allowed. Use only mark, encoding and title.");
            }
        }
        checkMark(root.get("mark"));
        checkEncoding(root.get("encoding"), fields);
        JsonNode title = root.get("title");
        if (title != null && !title.isString()) {
            throw new InvalidChartException("The title must be plain text.");
        }

        ObjectNode clean = (ObjectNode) root.deepCopy();
        clean.remove("$schema"); // the browser sets the schema itself
        return clean;
    }

    private static void checkMark(JsonNode mark) {
        if (mark == null) {
            throw new InvalidChartException("The spec needs a mark.");
        }
        if (mark.isString()) {
            requireIn(mark.asString(), MARKS, "mark");
            return;
        }
        if (!mark.isObject()) {
            throw new InvalidChartException("The mark must be text or an object.");
        }
        for (Map.Entry<String, JsonNode> e : mark.properties()) {
            requireIn(e.getKey(), MARK_KEYS, "mark property");
            if (!e.getValue().isValueNode()) {
                throw new InvalidChartException("Mark property '" + e.getKey() + "' must be a simple value.");
            }
        }
        if (mark.get("type") == null) {
            throw new InvalidChartException("The mark needs a type.");
        }
        requireIn(mark.get("type").asString(), MARKS, "mark");
    }

    private static void checkEncoding(JsonNode encoding, Set<String> fields) {
        if (encoding == null || !encoding.isObject() || encoding.isEmpty()) {
            throw new InvalidChartException("The spec needs an encoding with at least one channel.");
        }
        for (Map.Entry<String, JsonNode> e : encoding.properties()) {
            requireIn(e.getKey(), CHANNELS, "encoding channel");
            JsonNode value = e.getValue();
            if (e.getKey().equals("tooltip") && value.isArray()) {
                for (JsonNode item : value) {
                    checkChannel(item, fields);
                }
            } else {
                checkChannel(value, fields);
            }
        }
    }

    private static void checkChannel(JsonNode channel, Set<String> fields) {
        if (channel == null || !channel.isObject()) {
            throw new InvalidChartException("Each encoding channel must be an object.");
        }
        for (Map.Entry<String, JsonNode> e : channel.properties()) {
            String key = e.getKey();
            JsonNode v = e.getValue();
            requireIn(key, CHANNEL_KEYS, "encoding property");
            switch (key) {
                case "field" -> {
                    if (!v.isString() || !fields.contains(v.asString())) {
                        throw new InvalidChartException("Field '" + v.asString() + "' is not a column of the result.");
                    }
                }
                case "type" -> requireIn(v.asString(), TYPES, "type");
                case "aggregate" -> requireIn(v.asString(), AGGREGATES, "aggregate");
                case "timeUnit" -> requireIn(v.asString(), TIME_UNITS, "timeUnit");
                case "sort" -> {
                    if (!v.isNull() && !(v.isString() && SORT_VALUES.contains(v.asString()))) {
                        throw new InvalidChartException("sort must be one of " + SORT_VALUES + " or null.");
                    }
                }
                case "stack" -> {
                    if (!(v.isBoolean() || v.isNull() || (v.isString() && Set.of("zero", "normalize", "center").contains(v.asString())))) {
                        throw new InvalidChartException("stack must be true, false, null, zero, normalize or center.");
                    }
                }
                case "title" -> {
                    if (!v.isString() && !v.isNull()) {
                        throw new InvalidChartException("A channel title must be plain text.");
                    }
                }
                case "bin" -> {
                    if (!v.isBoolean()) {
                        checkSubObject(key, v);
                    }
                }
                default -> checkSubObject(key, v); // axis, legend, scale
            }
        }
        if (channel.get("field") == null && !"count".equals(channel.path("aggregate").asString(""))) {
            throw new InvalidChartException("Each channel needs a field (or aggregate: count).");
        }
    }

    private static void checkSubObject(String name, JsonNode v) {
        if (v.isNull() || (v.isBoolean() && !v.asBoolean())) {
            return; // e.g. "axis": null or "legend": false hides it
        }
        if (!v.isObject()) {
            throw new InvalidChartException("'" + name + "' must be an object.");
        }
        for (Map.Entry<String, JsonNode> e : v.properties()) {
            requireIn(e.getKey(), SUB_OBJECT_KEYS.get(name), name + " property");
            if (!e.getValue().isValueNode()) {
                throw new InvalidChartException(name + "." + e.getKey() + " must be a simple value.");
            }
        }
    }

    /** No string anywhere may be a URL or a script: no data can be loaded, no link opened. */
    private static void checkNoUrls(JsonNode node) {
        if (node.isString()) {
            String s = node.asString().toLowerCase().strip();
            if (s.contains("://") || s.startsWith("//") || s.startsWith("data:") || s.startsWith("javascript:")) {
                // The only URL we tolerate is Vega-Lite's own $schema, which we remove anyway.
                if (!s.startsWith("https://vega.github.io/schema/vega-lite/")) {
                    throw new InvalidChartException("URLs are not allowed in the chart spec.");
                }
            }
        }
        for (JsonNode child : node) {
            checkNoUrls(child);
        }
        if (node.isObject()) {
            for (Map.Entry<String, JsonNode> e : node.properties()) {
                checkNoUrls(JSON.getNodeFactory().stringNode(e.getKey())); // keys too
            }
        }
    }

    private static void requireIn(String value, Set<String> allowed, String what) {
        if (value == null || !allowed.contains(value)) {
            throw new InvalidChartException("The " + what + " '" + value + "' is not allowed.");
        }
    }

    /** The spec broke a rule. The message goes back to the Chart Agent once. */
    public static class InvalidChartException extends RuntimeException {
        public InvalidChartException(String message) {
            super(message);
        }
    }
}
