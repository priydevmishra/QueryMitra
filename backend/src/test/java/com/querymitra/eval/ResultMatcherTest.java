package com.querymitra.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResultMatcherTest {

    static final List<List<Object>> EXPECTED = List.of(List.of("Delhi", 13), List.of("Pune", 6));

    @Test
    void sameRowsInAnyOrderWithExtraColumns() {
        assertThat(ResultMatcher.matches(EXPECTED, List.of(List.of(6L, "pune "), List.of(13L, "Delhi")))).isTrue();
        assertThat(ResultMatcher.matches(EXPECTED,
                List.of(List.of("Delhi", 13L, "North"), List.of("Pune", 6L, "West")))).isTrue();
    }

    @Test
    void numbersMayDifferByRoundingOnly() {
        List<List<Object>> expected = List.of(List.<Object>of(1.43));
        assertThat(ResultMatcher.matches(expected, List.of(List.of(new BigDecimal("1.4325"))))).isTrue();
        assertThat(ResultMatcher.matches(expected, List.of(List.of(new BigDecimal("1.5"))))).isFalse();
        assertThat(ResultMatcher.matches(List.of(List.<Object>of(239675.0)),
                List.of(List.of(new BigDecimal("239675.00"))))).isTrue();
    }

    @Test
    void wrongValuesMissingRowsOrExtraRowsFail() {
        assertThat(ResultMatcher.matches(EXPECTED, List.of(List.of("Delhi", 13L), List.of("Pune", 7L)))).isFalse();
        assertThat(ResultMatcher.matches(EXPECTED, List.of(List.of("Delhi", 13L)))).isFalse();
        assertThat(ResultMatcher.matches(EXPECTED,
                List.of(List.of("Delhi", 13L), List.of("Pune", 6L), List.of("Goa", 1L)))).isFalse();
        assertThat(ResultMatcher.matches(EXPECTED, List.of(List.of("Delhi"), List.of("Pune")))).isFalse();
    }

    @Test
    void duplicateRowsAreCountedOnce() {
        List<List<Object>> twice = List.of(List.<Object>of(1), List.<Object>of(1));
        assertThat(ResultMatcher.matches(twice, List.of(List.of(1L), List.of(2L)))).isFalse();
        assertThat(ResultMatcher.matches(twice, List.of(List.of(1L), List.of(1L)))).isTrue();
    }
}
