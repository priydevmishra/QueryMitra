package com.querymitra.sql;

import com.querymitra.schema.SchemaInfo;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.AnalyticExpression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.JdbcNamedParameter;
import net.sf.jsqlparser.expression.JdbcParameter;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.UserVariable;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.select.Limit;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.TableFunction;
import net.sf.jsqlparser.statement.select.TableStatement;
import net.sf.jsqlparser.statement.select.Values;
import net.sf.jsqlparser.util.TablesNamesFinder;

/**
 * Checks SQL written by the LLM before it is allowed near the database.
 *
 * <p>The rules (numbers match the plan and the tests):
 * <ol>
 *   <li>exactly one statement, and it is a SELECT
 *   <li>no comments (so no MySQL "executable comments")
 *   <li>only tables from the configured database that we saw at startup
 *   <li>no system schemas (mysql, information_schema, performance_schema, sys)
 *   <li>only allowlisted functions
 *   <li>no SELECT ... INTO (no writing files or variables)
 *   <li>no locking reads (FOR UPDATE, FOR SHARE, LOCK IN SHARE MODE)
 *   <li>no user or system variables
 *   <li>a row limit is always present and never above the configured maximum
 * </ol>
 * Rule 10 (query timeout) is enforced by {@link QueryRunner}.
 *
 * <p>The SQL that runs is printed back from the checked syntax tree, not the model's own text.
 */
public class SqlValidator {

    static final Set<String> SYSTEM_SCHEMAS =
            Set.of("mysql", "information_schema", "performance_schema", "sys");

    private static final int MAX_SQL_LENGTH = 20_000;

    /** A name (plain or `quoted`) followed by "(": what a function call looks like as text. */
    private static final Pattern CALL = Pattern.compile("(\\.?)\\s*([A-Za-z_][A-Za-z0-9_$]*|`\\s*`)\\s*\\(");

    private final String database;
    private final Set<String> knownTables;
    private final int maxRows;

    public SqlValidator(SchemaInfo schema, int maxRows) {
        this.database = schema.database();
        this.knownTables = schema.tables().stream()
                .map(t -> t.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        this.maxRows = maxRows;
    }

    /** Returns the SQL to run, or throws {@link SqlRejectedException} saying which rule failed. */
    public String validate(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new SqlRejectedException("one-select", "The SQL is empty.");
        }
        if (sql.length() > MAX_SQL_LENGTH) {
            throw new SqlRejectedException("one-select", "The SQL is too long.");
        }

        // Rule 2 runs on the raw text, before parsing, because the parser would drop comments.
        CommentScanner.check(sql);
        checkTextSafetyNet(sql);

        Select select = parseSingleSelect(sql);   // rule 1
        Walker walker = new Walker();
        Set<String> tables;
        try {
            tables = walker.getTables((Statement) select);   // walks the whole tree: rules 5-8
        } catch (SqlRejectedException e) {
            throw e;
        } catch (RuntimeException e) {
            // Something the tree walker doesn't support: refuse rather than guess.
            throw new SqlRejectedException("one-select", "Unsupported SQL construct: " + e.getMessage());
        }
        checkTables(tables);                      // rules 3 and 4
        applyRowLimit(select);                    // rule 9
        return select.toString();
    }

    // ---- Rule 1 -----------------------------------------------------------------------------

    private static Select parseSingleSelect(String sql) {
        Statements statements;
        try {
            statements = CCJSqlParserUtil.parseStatements(sql);
        } catch (JSQLParserException e) {
            throw new SqlRejectedException("syntax", "The SQL could not be parsed: " + firstLine(e.getMessage()));
        }
        if (statements == null || statements.size() != 1) {
            throw new SqlRejectedException("one-select", "Exactly one statement is allowed.");
        }
        Statement statement = statements.get(0);
        if (!(statement instanceof Select select)
                || statement instanceof Values
                || statement instanceof TableStatement) {
            throw new SqlRejectedException("one-select", "Only SELECT queries are allowed.");
        }
        return select;
    }

    // ---- Rules 3 and 4 ----------------------------------------------------------------------

    private void checkTables(Set<String> tables) {
        for (String raw : tables) {
            String[] parts = raw.replace("`", "").replace("\"", "").split("\\.");
            String table;
            if (parts.length == 1) {
                table = parts[0];
            } else if (parts.length == 2) {
                String schema = parts[0];
                if (SYSTEM_SCHEMAS.contains(schema.toLowerCase(Locale.ROOT))) {
                    throw new SqlRejectedException("system-schema", "System schema '" + schema + "' is not allowed.");
                }
                if (!schema.equalsIgnoreCase(database)) {
                    throw new SqlRejectedException("tables", "Only tables in database '" + database
                            + "' are allowed, not '" + schema + "'.");
                }
                table = parts[1];
            } else {
                throw new SqlRejectedException("tables", "Table name '" + raw + "' is not allowed.");
            }
            if (SYSTEM_SCHEMAS.contains(table.toLowerCase(Locale.ROOT)) && !knownTables.contains(table.toLowerCase(Locale.ROOT))) {
                throw new SqlRejectedException("system-schema", "System schema '" + table + "' is not allowed.");
            }
            if (!knownTables.contains(table.toLowerCase(Locale.ROOT))) {
                throw new SqlRejectedException("tables", "Unknown table '" + table + "'.");
            }
        }
    }

    // ---- Rule 9 -----------------------------------------------------------------------------

    private void applyRowLimit(Select select) {
        Limit limit = select.getLimit();
        if (limit == null || limit.isLimitAll() || limit.isLimitNull() || limit.getRowCount() == null) {
            Limit fresh = new Limit().withRowCount(new LongValue(maxRows));
            if (limit != null && limit.getOffset() != null) {
                fresh.setOffset(limit.getOffset());
            }
            select.setLimit(fresh);
            return;
        }
        if (!(limit.getRowCount() instanceof LongValue count)) {
            throw new SqlRejectedException("row-limit", "LIMIT must be a plain number.");
        }
        if (limit.getOffset() != null && !(limit.getOffset() instanceof LongValue)) {
            throw new SqlRejectedException("row-limit", "OFFSET must be a plain number.");
        }
        if (count.getValue() > maxRows) {
            limit.setRowCount(new LongValue(maxRows));
        }
    }

    // ---- Text-level safety net (rules 5, 6, 8) ----------------------------------------------

    /**
     * A second, simpler check on the text, in case the tree walk ever misses a node:
     * every "name(" must be an allowlisted function or a keyword, and there must be no
     * variables, placeholders or INTO outside quotes.
     */
    private static void checkTextSafetyNet(String sql) {
        String code = SqlText.maskQuoted(sql);
        if (code.contains("@")) {
            throw new SqlRejectedException("variables", "Variables (@name, @@name) are not allowed.");
        }
        if (code.contains("?")) {
            throw new SqlRejectedException("variables", "Placeholders (?) are not allowed.");
        }
        if (Pattern.compile("\\b(INTO|OUTFILE|DUMPFILE)\\b", Pattern.CASE_INSENSITIVE).matcher(code).find()) {
            throw new SqlRejectedException("no-into", "SELECT ... INTO is not allowed.");
        }
        if (Pattern.compile("\\bFOR\\s+(UPDATE|SHARE)\\b|\\bLOCK\\s+IN\\b", Pattern.CASE_INSENSITIVE).matcher(code).find()) {
            throw new SqlRejectedException("no-locking", "Locking reads (FOR UPDATE / FOR SHARE) are not allowed.");
        }
        Matcher m = CALL.matcher(code);
        while (m.find()) {
            String name = m.group(2);
            if (!m.group(1).isEmpty()) {
                throw new SqlRejectedException("functions", "Qualified function names like x." + name + "() are not allowed.");
            }
            if (name.startsWith("`")) {
                throw new SqlRejectedException("functions", "Quoted function names are not allowed.");
            }
            String upper = name.toUpperCase(Locale.ROOT);
            if (!FunctionAllowlist.FUNCTIONS.contains(upper)
                    && !FunctionAllowlist.KEYWORDS_BEFORE_PARENTHESIS.contains(upper)) {
                throw new SqlRejectedException("functions", "Function " + upper + "() is not allowed.");
            }
        }
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "";
        }
        int nl = message.indexOf('\n');
        return nl < 0 ? message : message.substring(0, nl);
    }

    // ---- Tree walker (rules 5, 6, 7, 8) -----------------------------------------------------

    /**
     * JSqlParser's TablesNamesFinder already visits every part of a query to collect table names.
     * We extend it to also check functions, variables, INTO and locking on the way.
     */
    private static final class Walker extends TablesNamesFinder<Void> {

        @Override
        public <S> Void visit(Function function, S context) {
            if (function.getMultipartName() != null && function.getMultipartName().size() > 1) {
                throw new SqlRejectedException("functions",
                        "Qualified function names like " + function.getName() + "() are not allowed.");
            }
            if (!FunctionAllowlist.isAllowed(function.getName())) {
                throw new SqlRejectedException("functions",
                        "Function " + function.getName().toUpperCase(Locale.ROOT) + "() is not allowed.");
            }
            return super.visit(function, context);
        }

        @Override
        public <S> Void visit(AnalyticExpression analytic, S context) {
            if (!FunctionAllowlist.isAllowed(analytic.getName())) {
                throw new SqlRejectedException("functions",
                        "Function " + analytic.getName().toUpperCase(Locale.ROOT) + "() is not allowed.");
            }
            return super.visit(analytic, context);
        }

        @Override
        public <S> Void visit(PlainSelect plainSelect, S context) {
            if (plainSelect.getIntoTables() != null || plainSelect.getMySqlSelectIntoClause() != null) {
                throw new SqlRejectedException("no-into", "SELECT ... INTO is not allowed.");
            }
            checkLocking(plainSelect);
            return super.visit(plainSelect, context);
        }

        @Override
        public <S> Void visit(SetOperationList list, S context) {
            checkLocking(list);
            return super.visit(list, context);
        }

        @Override
        public <S> Void visit(UserVariable variable, S context) {
            throw new SqlRejectedException("variables", "Variables (@name, @@name) are not allowed.");
        }

        @Override
        public <S> Void visit(JdbcParameter parameter, S context) {
            throw new SqlRejectedException("variables", "Placeholders (?) are not allowed.");
        }

        @Override
        public <S> Void visit(JdbcNamedParameter parameter, S context) {
            throw new SqlRejectedException("variables", "Named placeholders (:name) are not allowed.");
        }

        @Override
        public <S> Void visit(TableFunction tableFunction, S context) {
            throw new SqlRejectedException("functions", "Table functions are not allowed.");
        }

        @Override
        public <S> Void visit(Values values, S context) {
            throw new SqlRejectedException("one-select", "VALUES lists are not allowed.");
        }

        private static void checkLocking(Select select) {
            if (select.getForMode() != null || select.getForUpdateTable() != null) {
                throw new SqlRejectedException("no-locking", "Locking reads (FOR UPDATE / FOR SHARE) are not allowed.");
            }
        }
    }
}
