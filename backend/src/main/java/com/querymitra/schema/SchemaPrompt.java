package com.querymitra.schema;

import java.util.List;

/**
 * Writes tables as compact text for the LLM prompt: names, types, keys and comments. No rows.
 *
 * <p>Comments are written by whoever designed the database, so we treat them as data: they are
 * put in quotes on one line, and characters that could break out of the prompt's
 * {@code <schema>} block are removed.
 */
public final class SchemaPrompt {

    private SchemaPrompt() {
    }

    public static String render(List<SchemaInfo.Table> tables) {
        StringBuilder sb = new StringBuilder();
        for (SchemaInfo.Table t : tables) {
            sb.append(t.isView() ? "View " : "Table ").append(t.name());
            appendComment(sb, t.comment());
            sb.append('\n');
            for (SchemaInfo.Column c : t.columns()) {
                sb.append("  ").append(c.name()).append(' ').append(c.type());
                if (c.primaryKey()) {
                    sb.append(" PRIMARY KEY");
                }
                if (!c.nullable()) {
                    sb.append(" NOT NULL");
                }
                appendComment(sb, c.comment());
                sb.append('\n');
            }
            for (SchemaInfo.ForeignKey fk : t.foreignKeys()) {
                sb.append("  FOREIGN KEY ").append(fk.column()).append(" -> ")
                        .append(fk.refTable()).append('.').append(fk.refColumn()).append('\n');
            }
            sb.append('\n');
        }
        return sb.toString().strip();
    }

    private static void appendComment(StringBuilder sb, String comment) {
        if (comment != null && !comment.isBlank()) {
            sb.append("  comment: \"").append(safe(comment)).append('"');
        }
    }

    /** One line, no quotes or angle brackets, at most 300 characters. */
    public static String safe(String text) {
        String s = text.replaceAll("[\\r\\n\\t]+", " ").replace("\"", "'").replace("<", "(").replace(">", ")");
        return s.length() > 300 ? s.substring(0, 300) + "..." : s;
    }
}
