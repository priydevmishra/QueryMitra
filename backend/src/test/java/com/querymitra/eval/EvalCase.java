package com.querymitra.eval;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * One evaluation question from eval/questions.yml.
 *
 * @param id       short id like c01 (clear) or a01 (ambiguous)
 * @param question the question as a user would type it
 * @param clarify  for an ambiguous question: what the user answers when the model asks; null for a clear one
 * @param sql      the hand-written reference query that produced {@code expected}
 * @param expected the rows a correct answer must contain
 */
public record EvalCase(String id, String question, String clarify, String sql, List<List<Object>> expected) {

    public static final Path FILE = Path.of("../eval/questions.yml");

    public boolean ambiguous() {
        return clarify != null;
    }

    @SuppressWarnings("unchecked")
    public static List<EvalCase> load() {
        try (InputStream in = Files.newInputStream(FILE)) {
            Map<String, Object> root = new Yaml().load(in);
            List<Map<String, Object>> questions = (List<Map<String, Object>>) root.get("questions");
            return questions.stream().map(q -> new EvalCase(
                    (String) q.get("id"),
                    (String) q.get("question"),
                    (String) q.get("clarify"),
                    (String) q.get("sql"),
                    (List<List<Object>>) q.get("expected"))).toList();
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + FILE.toAbsolutePath(), e);
        }
    }
}
