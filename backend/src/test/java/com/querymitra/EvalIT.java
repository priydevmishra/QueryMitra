package com.querymitra;

import static org.assertj.core.api.Assertions.assertThat;

import com.querymitra.agent.SqlWriter;
import com.querymitra.config.AiSettings;
import com.querymitra.eval.EvalCase;
import com.querymitra.eval.ResultMatcher;
import com.querymitra.service.AskEvent;
import com.querymitra.service.QuestionService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The real evaluation: asks the 30 questions in eval/questions.yml through the whole pipeline with the
 * real model, compares the result rows with the expected rows, and writes eval/report.md.
 *
 * <p>It costs money and takes several minutes, so it only runs when you ask for it:
 * {@code mvn verify -Dit.test=EvalIT -Dqm.eval=true} with XAI_API_KEY set.
 *
 * <p>Scoring, per question:
 * <ul>
 *   <li>clear question: pass if the answer's rows match. Asking a clarifying question counts as a miss.
 *   <li>ambiguous question: the model must ask first (guessing is a miss). We answer with the text from the
 *       file, and then the rows must match.
 * </ul>
 */
@SpringBootTest
@EnabledIf("com.querymitra.EvalIT#requested")
class EvalIT {

    static final Path REPORT = Path.of(System.getProperty("qm.eval.report", "../eval/report.md"));

    static boolean requested() {
        return Boolean.getBoolean("qm.eval") && LiveLlmIT.hasApiKey();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        // The key, base URL and models come from .env / the environment, like a real run.
        registry.add("querymitra.db.host", SampleDatabase.MYSQL::getHost);
        registry.add("querymitra.db.port", () -> SampleDatabase.MYSQL.getMappedPort(3306));
        registry.add("querymitra.db.name", () -> "shop");
        registry.add("querymitra.db.user", () -> SampleDatabase.RO_USER);
        registry.add("querymitra.db.password", () -> SampleDatabase.RO_PASSWORD);
        registry.add("querymitra.db.ssl-mode", () -> "REQUIRED");
        registry.add("querymitra.db.ssl-ca", () -> "");
        registry.add("querymitra.ai.today", () -> "2026-06-30");
        registry.add("querymitra.glossary-file", () -> "../glossary.txt");
        registry.add("querymitra.history-dir", () -> TestProperties.HISTORY_DIR.toString());
    }

    @Autowired
    QuestionService questions;

    @Autowired
    AiSettings ai;

    /** What happened to one question. */
    record Outcome(EvalCase evalCase, boolean pass, String reason, String askedQuestion, String sql, long ms) {
    }

    @Test
    void runTheEvaluation() throws IOException {
        List<Outcome> outcomes = new ArrayList<>();
        for (EvalCase c : EvalCase.load()) {
            long start = System.currentTimeMillis();
            Outcome o = evaluate(c, start);
            outcomes.add(o);
            System.out.printf("%s %s  %s%n", o.pass() ? "PASS" : "FAIL", c.id(), o.reason());
        }
        Files.writeString(REPORT, report(outcomes), StandardCharsets.UTF_8);
        assertThat(REPORT).exists();
    }

    private Outcome evaluate(EvalCase c, long start) {
        List<SqlWriter.Clarification> answers = new ArrayList<>();
        List<AskEvent> events = ask(c.question(), answers);
        AskEvent.Clarification asked = find(events, AskEvent.Clarification.class);
        String askedText = asked == null ? null : asked.clarifyQuestion();

        if (!c.ambiguous() && asked != null) {
            return new Outcome(c, false, "Asked a clarifying question that wasn't needed", askedText, null, since(start));
        }
        if (c.ambiguous()) {
            if (asked == null) {
                AskEvent.Result guessed = find(events, AskEvent.Result.class);
                return new Outcome(c, false, "Guessed instead of asking what the question meant", null,
                        guessed == null ? null : guessed.sql(), since(start));
            }
            // Answer in our own words, like typing in the free-text box. A second question gets the same answer.
            for (int round = 0; round < QuestionService.MAX_CLARIFY_ROUNDS && asked != null; round++) {
                answers.add(new SqlWriter.Clarification(asked.clarifyQuestion(), c.clarify()));
                events = ask(c.question(), answers);
                asked = find(events, AskEvent.Clarification.class);
            }
        }

        AskEvent.Result result = find(events, AskEvent.Result.class);
        AskEvent.Failure failure = find(events, AskEvent.Failure.class);
        if (result == null) {
            String why = failure != null ? "Failed: " + failure.message() : "No answer after the clarifications";
            return new Outcome(c, false, why, askedText, failure == null ? null : failure.lastSql(), since(start));
        }
        boolean pass = ResultMatcher.matches(c.expected(), result.result().rows());
        String reason = pass ? "Correct" : "Wrong result: expected " + c.expected() + ", got " + preview(result.result().rows());
        return new Outcome(c, pass, reason, askedText, result.sql(), since(start));
    }

    private List<AskEvent> ask(String question, List<SqlWriter.Clarification> answers) {
        List<AskEvent> events = new ArrayList<>();
        questions.ask(question, List.copyOf(answers), events::add);
        return events;
    }

    private static <T extends AskEvent> T find(List<AskEvent> events, Class<T> type) {
        return events.stream().filter(type::isInstance).map(type::cast).findFirst().orElse(null);
    }

    private static long since(long start) {
        return System.currentTimeMillis() - start;
    }

    private static String preview(List<List<Object>> rows) {
        return rows.size() <= 5 ? rows.toString() : rows.subList(0, 5) + " ... (" + rows.size() + " rows)";
    }

    private String report(List<Outcome> outcomes) {
        long passed = outcomes.stream().filter(Outcome::pass).count();
        List<Outcome> clear = outcomes.stream().filter(o -> !o.evalCase().ambiguous()).toList();
        List<Outcome> ambiguous = outcomes.stream().filter(o -> o.evalCase().ambiguous()).toList();
        long overAsked = clear.stream().filter(o -> o.askedQuestion() != null).count();
        long guessed = ambiguous.stream().filter(o -> o.reason().startsWith("Guessed")).count();

        StringBuilder md = new StringBuilder();
        md.append("# QueryMitra evaluation report\n\n");
        md.append("Run on ").append(LocalDate.now()).append(" against the sample database, with SQL model `")
                .append(ai.sqlModel()).append("` and chart model `").append(ai.chartModel())
                .append("`. \"Today\" was 2026-06-30. Results are compared by value, not by SQL text ")
                .append("(see `eval/questions.yml`).\n\n");
        md.append("## Summary\n\n");
        md.append("| | Correct | Accuracy |\n|---|---|---|\n");
        md.append(row("All questions", outcomes));
        md.append(row("Clear questions", clear));
        md.append(row("Ambiguous questions (must ask first)", ambiguous));
        md.append("\n- Clear questions where the model asked anyway: ").append(overAsked).append('\n');
        md.append("- Ambiguous questions where the model guessed instead of asking: ").append(guessed).append('\n');
        md.append("- Overall: **").append(passed).append(" of ").append(outcomes.size()).append("**\n\n");
        md.append("## Per question\n\n| Id | Question | Result | Time | Notes |\n|---|---|---|---|---|\n");
        for (Outcome o : outcomes) {
            md.append("| ").append(o.evalCase().id()).append(" | ").append(cell(o.evalCase().question()))
                    .append(" | ").append(o.pass() ? "PASS" : "FAIL")
                    .append(" | ").append(o.ms() / 1000).append(" s | ").append(cell(o.reason()));
            if (o.askedQuestion() != null) {
                md.append(" (asked: \"").append(cell(o.askedQuestion())).append("\")");
            }
            md.append(" |\n");
        }
        md.append("\n## SQL the model wrote\n\n");
        for (Outcome o : outcomes) {
            md.append("**").append(o.evalCase().id()).append("** ").append(o.evalCase().question()).append("\n\n```sql\n")
                    .append(o.sql() == null ? "-- no SQL" : o.sql()).append("\n```\n\n");
        }
        return md.toString();
    }

    private static String row(String label, List<Outcome> group) {
        long ok = group.stream().filter(Outcome::pass).count();
        long pct = group.isEmpty() ? 0 : Math.round(100.0 * ok / group.size());
        return "| " + label + " | " + ok + " / " + group.size() + " | " + pct + "% |\n";
    }

    private static String cell(String text) {
        return text.replace("|", "\\|").replace("\n", " ");
    }
}
