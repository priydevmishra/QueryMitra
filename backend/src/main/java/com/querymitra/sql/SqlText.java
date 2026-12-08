package com.querymitra.sql;

/**
 * Small helpers that look at SQL as plain text.
 *
 * <p>The main trick is {@link #maskQuoted}: it blanks out everything inside quotes, so later
 * checks (comments, function calls, variables) never get fooled by text inside a string like
 * {@code 'a -- b'}, and never miss something outside one.
 */
public final class SqlText {

    private SqlText() {
    }

    /**
     * Returns the SQL with the inside of every quoted part replaced by spaces. The quote
     * characters themselves stay, so positions and structure don't change.
     * <ul>
     *   <li>{@code '...'} and {@code "..."}: strings. Handles doubled quotes ({@code 'it''s'})
     *       and backslash escapes ({@code 'it\'s'}), as MySQL does.
     *   <li>{@code `...`}: quoted names. Handles doubled backticks.
     * </ul>
     *
     * @throws SqlRejectedException if a quote is never closed
     */
    public static String maskQuoted(String sql) {
        StringBuilder out = new StringBuilder(sql.length());
        int i = 0;
        while (i < sql.length()) {
            char c = sql.charAt(i);
            if (c != '\'' && c != '"' && c != '`') {
                out.append(c);
                i++;
                continue;
            }
            char quote = c;
            out.append(quote);
            i++;
            boolean closed = false;
            while (i < sql.length()) {
                char d = sql.charAt(i);
                if (d == '\\' && quote != '`' && i + 1 < sql.length()) {
                    out.append("  "); // escaped character, e.g. \' inside a string
                    i += 2;
                } else if (d == quote && i + 1 < sql.length() && sql.charAt(i + 1) == quote) {
                    out.append("  "); // doubled quote, e.g. '' inside a string
                    i += 2;
                } else if (d == quote) {
                    out.append(quote);
                    i++;
                    closed = true;
                    break;
                } else {
                    out.append(' ');
                    i++;
                }
            }
            if (!closed) {
                throw new SqlRejectedException("syntax", "A quote " + quote + " is never closed.");
            }
        }
        return out.toString();
    }
}
