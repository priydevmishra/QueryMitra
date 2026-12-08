package com.querymitra.service;

import com.querymitra.agent.ChartAnswer;
import com.querymitra.agent.ChartDesigner;
import com.querymitra.agent.SqlWriter;
import com.querymitra.agent.Verdict;
import com.querymitra.agent.Verifier;
import com.querymitra.agent.WriterAnswer;
import com.querymitra.chart.ChartSpecValidator;
import com.querymitra.config.AiSettings;
import com.querymitra.config.DbSettings;
import com.querymitra.glossary.Glossary;
import com.querymitra.schema.SchemaInfo;
import com.querymitra.schema.SchemaPrompt;
import com.querymitra.schema.StartupCheck;
import com.querymitra.schema.TableSelector;
import com.querymitra.sql.QueryResult;
import com.querymitra.sql.QueryRunner;
import com.querymitra.sql.SqlRejectedException;
import com.querymitra.sql.SqlValidator;
import java.time.LocalDate;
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
 *   <li>SQL Writer agent writes a query, or asks a clarifying question (then we stop and wait)
 *   <li>Java validator checks the query
 *   <li>Verifier agent checks joins, filters, date ranges and double counting
 *   <li>run it with a timeout
 *   <li>Chart Agent picks a chart, a single number or the table
 * </ol>
 * If validation, verification or running fails, the problem goes back to the SQL Writer.
 * At most 2 retries, then an honest failure message.
 *
 * <p>The server keeps no state between requests: a clarification answer comes back in the next
 * request, together with the original question.
 */
@Service
public class QuestionService {

    static final int MAX_RETRIES = 2;
    public static final int MAX_CLARIFY_ROUNDS = 2;

    private static final Logger log = LoggerFactory.getLogger(QuestionService.class);

    private final StartupCheck startup;
    private final SqlWriter writer;
    private final Verifier verifier;
    private final QueryRunner runner;
    private final ChartDesigner chartDesigner;
    private final DbSettings db;
    private final AiSettings ai;
    private final Glossary glossary;

    public QuestionService(StartupCheck startup, SqlWriter writer, Verifier verifier, QueryRunner runner,
                           ChartDesigner chartDesigner, DbSettings db, AiSettings ai, Glossary glossary) {
        this.startup = startup;
        this.writer = writer;
        this.verifier = verifier;
        this.runner = runner;
        this.chartDesigner = chartDesigner;
        this.db = db;
        this.ai = ai;
        this.glossary = glossary;
    }

    /** Thrown inside {@link #ask} when an AI call itself fails (bad key, network). Retrying won't help. */
    private static final class AiCallFailed extends RuntimeException {
        AiCallFailed(String agent, RuntimeException cause) {
            super(agent + " call failed: " + cause.getMessage(), cause);
        }
    }

    public void ask(String question, List<SqlWriter.Clarification> clarifications, Consumer<AskEvent> events) {
        try {
            answer(question, clarifications, events);
        } catch (AiCallFailed e) {
            log.warn("AI call failed", e);
            events.accept(new AskEvent.Failure("The AI service " + e.getMessage()
                    + ". Check XAI_API_KEY, XAI_BASE_URL and QM_SQL_MODEL in .env, and your internet connection.",
                    null));
        }
    }

    private void answer(String question, List<SqlWriter.Clarification> clarifications, Consumer<AskEvent> events) {
        SchemaInfo schema = startup.schema();
        LocalDate today = ai.todayDate();

        // Step 1: which tables the model sees. The clarification answers count as part of the question,
        // and so do the definitions of glossary terms the question uses ("revenue" -> orders columns).
        StringBuilder searchText = new StringBuilder(question);
        clarifications.forEach(c -> searchText.append(' ').append(c.answer()));
        glossary.usedIn(searchText.toString()).forEach(t -> searchText.append(' ').append(t.definition()));
        String glossaryText = glossary.render();
        List<SchemaInfo.Table> tables =
                new TableSelector(ai.maxSchemaTables(), ai.maxSchemaChars()).select(schema, searchText.toString());
        String schemaText = SchemaPrompt.render(tables);
        events.accept(step("schema", "Reading schema", AskEvent.Step.DONE,
                "Using " + tables.size() + " of " + schema.tables().size() + " tables: "
                        + String.join(", ", tables.stream().map(SchemaInfo.Table::name).toList())));

        SqlValidator validator = new SqlValidator(schema, db.maxRows());
        ClarificationCheck clarificationCheck = new ClarificationCheck(schema);
        ErrorScrubber scrubber = new ErrorScrubber(schema);
        List<SqlWriter.FailedAttempt> failed = new ArrayList<>();
        String lastSql = null;
        String lastProblem = null;

        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            String suffix = attempt == 0 ? "" : " (retry " + attempt + " of " + MAX_RETRIES + ")";

            // Step 2: SQL Writer.
            events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.RUNNING, null));
            WriterAnswer answer;
            try {
                answer = writer.write(new SqlWriter.Request(question, schemaText, glossaryText, today,
                        List.copyOf(clarifications), List.copyOf(failed)));
            } catch (RuntimeException e) {
                events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.FAILED, e.getMessage()));
                throw new AiCallFailed("SQL Writer", e);
            }

            // Step 2b: the writer asked what the user meant.
            if (answer.kind() == WriterAnswer.Kind.CLARIFY) {
                if (clarifications.size() >= MAX_CLARIFY_ROUNDS) {
                    events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.FAILED, "Still unclear"));
                    events.accept(new AskEvent.Failure("The question is still unclear after "
                            + MAX_CLARIFY_ROUNDS + " clarifications. Please rephrase it with more detail, for example "
                            + "which measure, time period or status you mean.", null));
                    return;
                }
                List<String> problems = clarificationCheck.problems(answer);
                if (!problems.isEmpty()) {
                    lastProblem = "Invalid clarifying question: " + String.join(" ", problems);
                    events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.FAILED, lastProblem));
                    failed.add(new SqlWriter.FailedAttempt("(clarifying question, no SQL)", lastProblem));
                    continue;
                }
                events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.DONE, "The question needs a clarification"));
                events.accept(new AskEvent.Clarification(answer.clarifyQuestion(), answer.optionsOrEmpty().stream()
                        .map(o -> new AskEvent.Clarification.Option(o.label(), o.meaning())).toList()));
                return;
            }

            String draftSql = answer.sql() == null ? "" : answer.sql();
            lastSql = draftSql;
            List<String> assumptions = answer.assumptionsOrEmpty();
            events.accept(step("write", "Writing SQL" + suffix, AskEvent.Step.DONE, draftSql));

            // Step 3: Java validation.
            String safeSql;
            try {
                safeSql = validator.validate(draftSql);
                events.accept(step("validate", "Checking SQL safety" + suffix, AskEvent.Step.DONE,
                        "One read-only SELECT, known tables, allowed functions, row limit " + db.maxRows()));
            } catch (SqlRejectedException e) {
                lastProblem = "Rejected by the safety check (" + e.rule() + "): " + e.getMessage();
                events.accept(step("validate", "Checking SQL safety" + suffix, AskEvent.Step.FAILED, lastProblem));
                failed.add(new SqlWriter.FailedAttempt(draftSql, lastProblem));
                continue;
            }

            // Step 4: Verifier agent.
            events.accept(step("verify", "Verifying the logic" + suffix, AskEvent.Step.RUNNING, null));
            Verdict verdict;
            try {
                verdict = verifier.verify(new Verifier.Request(question, List.copyOf(clarifications), schemaText,
                        glossaryText, today, safeSql, assumptions));
            } catch (RuntimeException e) {
                events.accept(step("verify", "Verifying the logic" + suffix, AskEvent.Step.FAILED, e.getMessage()));
                throw new AiCallFailed("Verifier", e);
            }
            if (!verdict.ok()) {
                List<String> problems = verdict.problemsOrEmpty().isEmpty()
                        ? List.of("The verifier found a problem but gave no details.")
                        : verdict.problemsOrEmpty();
                lastProblem = "The verifier found problems: " + String.join(" ", problems);
                events.accept(step("verify", "Verifying the logic" + suffix, AskEvent.Step.FAILED, lastProblem));
                failed.add(new SqlWriter.FailedAttempt(safeSql, lastProblem));
                continue;
            }
            events.accept(step("verify", "Verifying the logic" + suffix, AskEvent.Step.DONE,
                    "Joins, filters, date ranges and double counting look right"));

            // Step 5: run.
            events.accept(step("run", "Running query" + suffix, AskEvent.Step.RUNNING, null));
            try {
                QueryResult result = runner.run(safeSql);
                events.accept(step("run", "Running query" + suffix, AskEvent.Step.DONE,
                        result.rowCount() + " rows in " + result.elapsedMs() + " ms"
                                + (result.truncated() ? " (row limit reached)" : "")));
                events.accept(new AskEvent.Result(question, safeSql, assumptions, result));
                events.accept(chooseChart(question, result, events));
                return;
            } catch (QueryRunner.QueryFailedException e) {
                lastProblem = e.getMessage();
                events.accept(step("run", "Running query" + suffix, AskEvent.Step.FAILED, lastProblem));
                String forModel = e.timedOut()
                        ? lastProblem + " Write a simpler, faster query."
                        : scrubber.scrub(lastProblem, draftSql);
                failed.add(new SqlWriter.FailedAttempt(safeSql, forModel));
            }
        }

        events.accept(new AskEvent.Failure("I couldn't write a correct, working query for this question after "
                + (MAX_RETRIES + 1) + " attempts. Last problem: " + lastProblem
                + " Try rephrasing the question or naming the tables or columns you mean.", lastSql));
    }

    /**
     * Step 6: how to show the result. Simple cases are decided in Java without calling the model.
     * The Chart Agent sees only column names, kinds and the row count. A chart problem never fails
     * the answer: we fall back to the table.
     */
    AskEvent.Chart chooseChart(String question, QueryResult result, Consumer<AskEvent> events) {
        if (result.rowCount() == 0) {
            return new AskEvent.Chart("TABLE", "There are no rows to chart.", null);
        }
        if (result.rowCount() == 1 && result.columns().size() == 1) {
            return new AskEvent.Chart("NUMBER", "The answer is a single value.", null);
        }
        events.accept(step("chart", "Choosing a chart", AskEvent.Step.RUNNING, null));
        String problem = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            ChartAnswer answer;
            try {
                answer = chartDesigner.design(
                        new ChartDesigner.Request(question, result.columns(), result.rowCount(), problem));
            } catch (RuntimeException e) {
                log.warn("Chart Agent call failed", e);
                events.accept(step("chart", "Choosing a chart", AskEvent.Step.FAILED, e.getMessage()));
                return new AskEvent.Chart("TABLE", "The chart step failed, so here is the table.", null);
            }
            if (answer.kind() != ChartAnswer.Kind.CHART) {
                events.accept(step("chart", "Choosing a chart", AskEvent.Step.DONE, answer.reason()));
                return new AskEvent.Chart(answer.kind().name(), answer.reason(), null);
            }
            try {
                var spec = ChartSpecValidator.validate(answer.spec(), result.columns());
                events.accept(step("chart", "Choosing a chart", AskEvent.Step.DONE, answer.reason()));
                return new AskEvent.Chart("CHART", answer.reason(), spec);
            } catch (ChartSpecValidator.InvalidChartException e) {
                problem = e.getMessage();
            }
        }
        events.accept(step("chart", "Choosing a chart", AskEvent.Step.FAILED, "Rejected chart spec: " + problem));
        return new AskEvent.Chart("TABLE", "The suggested chart wasn't safe to show, so here is the table.", null);
    }

    private static AskEvent.Step step(String id, String label, String status, String detail) {
        return new AskEvent.Step(id, label, status, detail);
    }
}
