package com.querymitra.sql;

/**
 * Rule 2: no comments at all.
 *
 * <p>MySQL runs code hidden in "executable comments" such as {@code /*!50000 DROP TABLE x *}{@code /}.
 * Generated SQL never needs comments, so we simply reject {@code /*}, {@code --} and {@code #}
 * anywhere outside quotes. That also covers optimizer hints ({@code /*+ ... *}{@code /}).
 */
public final class CommentScanner {

    private CommentScanner() {
    }

    public static void check(String sql) {
        String code = SqlText.maskQuoted(sql);
        if (code.contains("/*") || code.contains("*/")) {
            throw new SqlRejectedException("no-comments", "SQL comments (/* ... */) are not allowed.");
        }
        if (code.contains("--")) {
            throw new SqlRejectedException("no-comments", "SQL comments (--) are not allowed.");
        }
        if (code.contains("#")) {
            throw new SqlRejectedException("no-comments", "SQL comments (#) are not allowed.");
        }
    }
}
