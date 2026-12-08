package com.querymitra.service;

import com.querymitra.agent.WriterAnswer;
import com.querymitra.schema.SchemaInfo;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks a clarifying question from the SQL Writer before we show it to the user:
 * a question, 2 to 4 options, each with a label and a meaning, and each naming only tables and
 * columns that exist. So the user is never offered a meaning the data can't support.
 */
public final class ClarificationCheck {

    private final Set<String> tables = new HashSet<>();
    private final Set<String> columns = new HashSet<>(); // "table.column"

    public ClarificationCheck(SchemaInfo schema) {
        for (SchemaInfo.Table t : schema.tables()) {
            String table = t.name().toLowerCase(Locale.ROOT);
            tables.add(table);
            t.columns().forEach(c -> columns.add(table + "." + c.name().toLowerCase(Locale.ROOT)));
        }
    }

    /** Returns the problems; empty means the clarification is fine to show. */
    public List<String> problems(WriterAnswer answer) {
        List<String> problems = new ArrayList<>();
        if (answer.clarifyQuestion() == null || answer.clarifyQuestion().isBlank()) {
            problems.add("The clarifying question is empty.");
        }
        List<WriterAnswer.Option> options = answer.optionsOrEmpty();
        if (options.size() < 2 || options.size() > 4) {
            problems.add("Give 2 to 4 options, not " + options.size() + ".");
        }
        for (WriterAnswer.Option o : options) {
            if (o.label() == null || o.label().isBlank() || o.meaning() == null || o.meaning().isBlank()) {
                problems.add("Every option needs a label and a meaning.");
                continue;
            }
            for (String use : o.uses() == null ? List.<String>of() : o.uses()) {
                String name = use.replace("`", "").trim().toLowerCase(Locale.ROOT);
                boolean known = name.contains(".") ? columns.contains(name) : tables.contains(name);
                if (!known) {
                    problems.add("Option '" + o.label() + "' uses '" + use + "', which is not in the schema.");
                }
            }
        }
        return problems;
    }
}
