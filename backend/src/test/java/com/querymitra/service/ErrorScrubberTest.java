package com.querymitra.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.querymitra.sql.SqlValidatorTest;
import org.junit.jupiter.api.Test;

class ErrorScrubberTest {

    final ErrorScrubber scrubber = new ErrorScrubber(SqlValidatorTest.SCHEMA);

    @Test
    void keepsNamesTheModelWrote() {
        String sql = "SELECT o.totl FROM orders o";
        assertThat(scrubber.scrub("Unknown column 'o.totl' in 'field list'", sql))
                .isEqualTo("Unknown column 'o.totl' in 'field list'");
    }

    @Test
    void keepsSchemaNames() {
        assertThat(scrubber.scrub("Column 'customer_id' in where clause is ambiguous", "SELECT 1"))
                .contains("'customer_id'");
    }

    @Test
    void hidesValuesThatCameFromTheDatabase() {
        assertThat(scrubber.scrub("Truncated incorrect DOUBLE value: 'ishaan.sharma1@example.com'",
                "SELECT email + 1 FROM customers"))
                .isEqualTo("Truncated incorrect DOUBLE value: '?'");
    }
}
