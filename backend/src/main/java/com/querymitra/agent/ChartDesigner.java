package com.querymitra.agent;

import com.querymitra.sql.QueryResult;
import java.util.List;

/** Chooses how to show a result. An interface so tests can fake it. */
public interface ChartDesigner {

    /**
     * What the Chart Agent sees: the question, column names and kinds, and how many rows there
     * are. Never the values.
     */
    record Request(String question, List<QueryResult.ColumnInfo> columns, int rowCount, String previousProblem) {
    }

    ChartAnswer design(Request request);
}
