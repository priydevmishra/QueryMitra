package com.querymitra.sql;

import java.util.List;

/**
 * The rows a query returned, ready to send to the browser as JSON.
 *
 * <p>These rows go to the browser only. They are never sent to the LLM.
 *
 * @param columns   column names and kinds, in order
 * @param rows      one list of values per row
 * @param truncated true when the row limit was reached, so there may be more rows
 * @param elapsedMs how long the query took
 */
public record QueryResult(List<ColumnInfo> columns, List<List<Object>> rows, boolean truncated, long elapsedMs) {

    /** What kind of values a column holds. The chart step only ever sees this, never the values. */
    public enum Kind { NUMBER, DATE, TEXT, BOOLEAN }

    public record ColumnInfo(String name, String sqlType, Kind kind) {
    }

    public int rowCount() {
        return rows.size();
    }
}
