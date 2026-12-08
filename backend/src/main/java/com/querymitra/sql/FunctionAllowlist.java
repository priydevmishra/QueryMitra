package com.querymitra.sql;

import java.util.Set;

/**
 * Rule 5: the only SQL functions generated queries may call.
 *
 * <p>An allowlist fails safe: a function we didn't think about (SLEEP, BENCHMARK, LOAD_FILE,
 * GET_LOCK, USER(), a stored function...) is rejected without us having to know it exists.
 * NOW() and CURDATE() are left out on purpose: the prompt tells the model what "today" is, so
 * the same question always gives the same SQL and the same answer.
 */
public final class FunctionAllowlist {

    private FunctionAllowlist() {
    }

    public static final Set<String> FUNCTIONS = Set.of(
            // Aggregates
            "COUNT", "SUM", "AVG", "MIN", "MAX", "GROUP_CONCAT",
            "STD", "STDDEV", "STDDEV_POP", "STDDEV_SAMP", "VARIANCE", "VAR_POP", "VAR_SAMP",
            // Math
            "ROUND", "ABS", "CEIL", "CEILING", "FLOOR", "TRUNCATE", "MOD", "POWER", "POW", "SQRT",
            "SIGN", "GREATEST", "LEAST", "EXP", "LN", "LOG", "LOG10", "LOG2",
            // Text
            "CONCAT", "CONCAT_WS", "LOWER", "UPPER", "LCASE", "UCASE", "TRIM", "LTRIM", "RTRIM",
            "SUBSTRING", "SUBSTR", "LEFT", "RIGHT", "LENGTH", "CHAR_LENGTH", "REPLACE", "LOCATE",
            "INSTR", "LPAD", "RPAD", "REVERSE",
            // NULL handling and conditions
            "COALESCE", "IFNULL", "NULLIF", "IF", "ISNULL",
            // Dates
            "DATE", "TIME", "YEAR", "MONTH", "DAY", "DAYOFMONTH", "DAYOFWEEK", "DAYOFYEAR",
            "WEEKDAY", "WEEK", "WEEKOFYEAR", "YEARWEEK", "QUARTER", "MONTHNAME", "DAYNAME",
            "HOUR", "MINUTE", "SECOND", "DATE_FORMAT", "DATE_ADD", "DATE_SUB", "ADDDATE",
            "SUBDATE", "DATEDIFF", "TIMESTAMPDIFF", "TIMESTAMPADD", "LAST_DAY", "MAKEDATE",
            "STR_TO_DATE", "EXTRACT",
            // Types
            "CAST", "CONVERT",
            // Window functions
            "ROW_NUMBER", "RANK", "DENSE_RANK", "NTILE", "LAG", "LEAD", "FIRST_VALUE",
            "LAST_VALUE", "PERCENT_RANK", "CUME_DIST");

    /**
     * Words that may stand right before "(" without being a function call, for example
     * {@code IN (1, 2)}, {@code OVER (...)} or {@code CAST(x AS DECIMAL(10,2))}. Used only by
     * the text-level safety net in {@link SqlValidator}.
     */
    static final Set<String> KEYWORDS_BEFORE_PARENTHESIS = Set.of(
            "IN", "EXISTS", "OVER", "AS", "FROM", "JOIN", "ON", "AND", "OR", "NOT", "XOR",
            "WHEN", "THEN", "ELSE", "SELECT", "WHERE", "BY", "ALL", "ANY", "SOME", "USING",
            "INTERVAL", "DISTINCT", "CASE", "UNION", "INTERSECT", "EXCEPT", "IS", "WITH",
            "HAVING", "LATERAL",
            // Type names inside CAST(... AS DECIMAL(10,2))
            "DECIMAL", "NUMERIC", "CHAR", "DATETIME", "FLOAT", "DOUBLE");

    public static boolean isAllowed(String name) {
        return FUNCTIONS.contains(name.toUpperCase());
    }
}
