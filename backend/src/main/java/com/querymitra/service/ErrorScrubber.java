package com.querymitra.service;

import com.querymitra.schema.SchemaInfo;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cleans a MySQL error message before it is sent back to the LLM for a retry.
 *
 * <p>Error messages quote things in single quotes. Usually that's a name ("Unknown column
 * 'o.total'"), but it could be a value. Our rule is that no data goes to the LLM, so we keep a
 * quoted part only when it is a table or column name, one of MySQL's clause names, or text the
 * model itself wrote in its SQL (then it can't be data from the database). Anything else
 * becomes '?'.
 */
public final class ErrorScrubber {

    private static final Pattern QUOTED = Pattern.compile("'([^']*)'");
    private static final Pattern NAME_PATH = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*){0,2}");
    private static final Set<String> CLAUSES = Set.of(
            "field list", "where clause", "on clause", "order clause", "group statement", "having clause");

    private final Set<String> names = new HashSet<>();

    public ErrorScrubber(SchemaInfo schema) {
        names.add(schema.database().toLowerCase(Locale.ROOT));
        for (SchemaInfo.Table t : schema.tables()) {
            names.add(t.name().toLowerCase(Locale.ROOT));
            t.columns().forEach(c -> names.add(c.name().toLowerCase(Locale.ROOT)));
        }
    }

    public String scrub(String message, String sql) {
        String writtenByModel = sql == null ? "" : sql.toLowerCase(Locale.ROOT);
        if (message == null) {
            return "";
        }
        Matcher m = QUOTED.matcher(message);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String inside = m.group(1);
            String keep = isSafe(inside) || (inside.length() >= 3 && writtenByModel.contains(inside.toLowerCase(Locale.ROOT)))
                    ? inside : "?";
            m.appendReplacement(sb, Matcher.quoteReplacement("'" + keep + "'"));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private boolean isSafe(String text) {
        if (CLAUSES.contains(text.toLowerCase(Locale.ROOT))) {
            return true;
        }
        if (!NAME_PATH.matcher(text).matches()) {
            return false;
        }
        // "o.total": the last part must be a known name; earlier parts are table aliases or names.
        String[] parts = text.toLowerCase(Locale.ROOT).split("\\.");
        return names.contains(parts[parts.length - 1]) || (parts.length > 1 && names.contains(parts[0]));
    }
}
