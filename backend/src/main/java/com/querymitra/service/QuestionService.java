package com.querymitra.service;

import com.querymitra.agent.SqlDraft;
import com.querymitra.agent.SqlWriter;
import com.querymitra.config.AiSettings;
import com.querymitra.config.DbSettings;
import com.querymitra.schema.SchemaInfo;
import com.querymitra.schema.SchemaPrompt;
import com.querymitra.schema.StartupCheck;
import com.querymitra.schema.TableSelector;
import com.querymitra.sql.QueryResult;
import com.querymitra.sql.QueryRunner;
import com.querymitra.sql.SqlRejectedException;
import com.querymitra.sql.SqlValidator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Answers one question by running the steps in order, and reports each step as it happens:
 * <ol>
 *   <li>pick the tables to show the model
 *   <li>SQL Writer agent writes a query
 *   <li>Java validator checks it
 *   <li>run it with a timeout
 * </ol>
 * If validation or running fails, the problem goes back to the SQL Writer. At most 2 retries,
 * then an honest failure message.
 */
@Service
public class QuestionService {

    static final int MAX_RETRIES = 2;

    private static final Logger log = LoggerFactory.getLogger(QuestionService.class);

    private final StartupCheck startup;
    private final SqlWriter writer;
    private final QueryRunner runner;
    private final DbSettings db;
    private final AiSettings ai;

    public QuestionService(StartupCheck startup, SqlWriter writer, QueryRunner runner, DbSettings db, AiSettings ai) {
        this.startup = startup;
        this.writer = writer;
        this.runner = runner;
        this.db = db;
        this.ai = ai;
    }

    public void ask(String question, Consumer<AskEvent> events) {
        SchemaInfo schema = startup.schema();

        // Step 1: which tables the model sees.
        List<SchemaInfo.Table> tables =
                new TableSelector(ai.maxSchemaTables(), ai.maxSchemaChars()).select(schema, question);
        String schemaText = SchemaPrompt.render(tables);
        events.accept(step("schema", "Reading schema", AskEvent.Step.DONE,
                "Using " + tables.size() + " of " + schema.tables().size() + " tables: "
                        + String.join(", ", tables.stream().map(SchemaInfo.Table::name).toList())));

        SqlValidator validator = new SqlValidator(schema, db.maxRows());
        ErrorScrubber scrubber = new ErrorScrubber(schema);
        List<SqlWriter.FailedAttempt> failed = new ArrayList<>();
        String lastSql = null;
        String lastProblem = null;

        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            String suffix = attempt == 0 ? "" : " (retry " + attempt + " of " + MAX_RETRIES + ")";

            // Step 2: SQL Writer.
            events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.RUNNING, null));
            SqlDraft draft;
            try {
                draft = writer.write(new SqlWriter.Request(question, schemaText, ai.todayDate(), List.copyOf(failed)));
            } catch (RuntimeException e) {
                // The AI service itself failed (wrong key, network, rate limit). Retrying won't help.
                log.warn("SQL Writer call failed", e);
                events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.FAILED, e.getMessage()));
                events.accept(new AskEvent.Failure("The AI service call failed: " + e.getMessage()
                        + ". Check XAI_API_KEY, XAI_BASE_URL and QM_SQL_MODEL in .env, and your internet connection.",
                        lastSql));
                return;
            }
            lastSql = draft.sql();
            List<String> assumptions = draft.assumptions() == null ? List.of() : draft.assumptions();
            events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.DONE, draft.sql()));

            // Step 3: validation.
            String safeSql;
            try {
                safeSql = validator.validate(draft.sql());
                events.accept(step("validate", "Checking SQL safety" + suffix, AskEvent.Step.DONE,
                        "One read-only SELECT, known tables, allowed functions, row limit " + db.maxRows()));
            } catch (SqlRejectedException e) {
                lastProblem = "Rejected by the safety check (" + e.rule() + "): " + e.getMessage();
                events.accept(step("validate", "Checking SQL safety" + suffix, AskEvent.Step.FAILED, lastProblem));
                failed.add(new SqlWriter.FailedAttempt(draft.sql(), lastProblem));
                continue;
            }

            // Step 4: run.
            events.accept(step("run", "Running query" + suffix, AskEvent.Step.RUNNING, null));
            try {
                QueryResult result = runner.run(safeSql);
                events.accept(step("run", "Running query" + suffix, AskEvent.Step.DONE,
                        result.rowCount() + " rows in " + result.elapsedMs() + " ms"
                                + (result.truncated() ? " (row limit reached)" : "")));
                events.accept(new AskEvent.Result(question, safeSql, assumptions, result));
                return;
            } catch (QueryRunner.QueryFailedException e) {
                lastProblem = e.getMessage();
                events.accept(step("run", "Running query" + suffix, AskEvent.Step.FAILED, lastProblem));
                String forModel = e.timedOut()
                        ? lastProblem + " Write a simpler, faster query."
                        : scrubber.scrub(lastProblem, draft.sql());
                failed.add(new SqlWriter.FailedAttempt(safeSql, forModel));
            }
        }

        events.accept(new AskEvent.Failure("I couldn't write a working query for this question after "
                + (MAX_RETRIES + 1) + " attempts. Last problem: " + lastProblem
                + " Try rephrasing the question or naming the tables or columns you mean.", lastSql));
    }

    private static AskEvent.Step step(String id, String label, String status, String detail) {
        return new AskEvent.Step(id, label, status, detail);
    }
}
