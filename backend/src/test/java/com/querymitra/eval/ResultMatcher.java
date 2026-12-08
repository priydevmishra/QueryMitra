package com.querymitra.eval;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Decides if a query result answers the question, by comparing values, not SQL text.
 *
 * <p>Rules, so that different but correct SQL still passes:
 * <ul>
 *   <li>the number of rows must be the same
 *   <li>row order doesn't matter
 *   <li>column names and column order don't matter, and extra columns are allowed
 *       (for example the model also returns the city next to the revenue)
 *   <li>numbers are equal if they differ by at most 0.01 (rounding)
 *   <li>text is compared ignoring case and surrounding spaces
 * </ul>
 */
public final class ResultMatcher {

    private ResultMatcher() {
    }

    public static boolean matches(List<List<Object>> expected, List<List<Object>> actual) {
        if (expected.size() != actual.size()) {
            return false;
        }
        if (expected.isEmpty()) {
            return true;
        }
        int wanted = expected.getFirst().size();
        int available = actual.getFirst().size();
        // Try every way to pick `wanted` columns of the answer, in every order. There are only a few columns.
        for (List<Integer> pick : picks(wanted, available, new ArrayList<>())) {
            if (sameRows(expected, project(actual, pick))) {
                return true;
            }
        }
        return false;
    }

    private static List<List<Integer>> picks(int wanted, int available, List<Integer> soFar) {
        if (soFar.size() == wanted) {
            return List.of(List.copyOf(soFar));
        }
        List<List<Integer>> all = new ArrayList<>();
        for (int c = 0; c < available; c++) {
            if (!soFar.contains(c)) {
                soFar.add(c);
                all.addAll(picks(wanted, available, soFar));
                soFar.removeLast();
            }
        }
        return all;
    }

    private static List<List<Object>> project(List<List<Object>> rows, List<Integer> columns) {
        return rows.stream().map(row -> columns.stream().map(row::get).toList()).toList();
    }

    /** Same rows in any order: each expected row uses up one equal actual row. */
    private static boolean sameRows(List<List<Object>> expected, List<List<Object>> actual) {
        List<List<Object>> left = new ArrayList<>(actual);
        for (List<Object> row : expected) {
            int i = indexOf(left, row);
            if (i < 0) {
                return false;
            }
            left.remove(i);
        }
        return true;
    }

    private static int indexOf(List<List<Object>> rows, List<Object> wanted) {
        for (int i = 0; i < rows.size(); i++) {
            if (sameRow(rows.get(i), wanted)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean sameRow(List<Object> a, List<Object> b) {
        for (int i = 0; i < a.size(); i++) {
            if (!sameValue(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }

    static boolean sameValue(Object a, Object b) {
        if (a == null || b == null) {
            return a == b;
        }
        BigDecimal x = number(a);
        BigDecimal y = number(b);
        if (x != null && y != null) {
            return x.subtract(y).abs().compareTo(new BigDecimal("0.01")) <= 0;
        }
        return a.toString().strip().toLowerCase(Locale.ROOT).equals(b.toString().strip().toLowerCase(Locale.ROOT));
    }

    private static BigDecimal number(Object value) {
        if (value instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        try {
            return new BigDecimal(value.toString().strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
