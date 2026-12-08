package com.querymitra.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SqlTextTest {

    @Test
    void masksStringContentsButKeepsQuotes() {
        assertThat(SqlText.maskQuoted("SELECT 'a--b' FROM t")).isEqualTo("SELECT '    ' FROM t");
    }

    @Test
    void handlesDoubledQuotesAndBackslashEscapes() {
        assertThat(SqlText.maskQuoted("'it''s' x 'it\\'s' y")).doesNotContain("it").contains(" x ").endsWith(" y");
    }

    @Test
    void masksQuotedNames() {
        assertThat(SqlText.maskQuoted("SELECT `we#ird` FROM t")).isEqualTo("SELECT `      ` FROM t");
    }

    @Test
    void anEscapedQuoteCannotHideAComment() {
        // 'abc\' -- the backslash escapes the quote, so the string continues: no comment outside it.
        String masked = SqlText.maskQuoted("SELECT 'abc\\' -- still inside' FROM t");
        assertThat(masked).doesNotContain("--");
    }

    @Test
    void unclosedQuoteIsRejected() {
        assertThatThrownBy(() -> SqlText.maskQuoted("SELECT 'abc")).isInstanceOf(SqlRejectedException.class);
    }
}
