package com.querymitra.schema;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Picks which tables go into the prompt.
 *
 * <p>Small schema (default: at most 40 tables and 12,000 characters): send everything, which
 * gives the best answers. Large schema: keep tables whose name or column names match a word
 * of the question (or glossary), plus the tables they are linked to by foreign keys.
 * A simple keyword match, no embeddings, so it is easy to explain and predict.
 */
public final class TableSelector {

    private final int maxTables;
    private final int maxChars;

    public TableSelector(int maxTables, int maxChars) {
        this.maxTables = maxTables;
        this.maxChars = maxChars;
    }

    public List<SchemaInfo.Table> select(SchemaInfo schema, String question) {
        List<SchemaInfo.Table> all = schema.tables();
        if (all.size() <= maxTables && SchemaPrompt.render(all).length() <= maxChars) {
            return all;
        }

        Set<String> words = words(question);
        Set<SchemaInfo.Table> picked = new LinkedHashSet<>();
        for (SchemaInfo.Table t : all) {
            if (matches(t.name(), words) || t.columns().stream().anyMatch(c -> matches(c.name(), words))) {
                picked.add(t);
            }
        }
        // Add tables linked by foreign keys, in both directions, so joins are possible.
        Set<SchemaInfo.Table> linked = new LinkedHashSet<>();
        for (SchemaInfo.Table t : picked) {
            for (SchemaInfo.Table other : all) {
                boolean tPointsToOther = t.foreignKeys().stream().anyMatch(fk -> fk.refTable().equals(other.name()));
                boolean otherPointsToT = other.foreignKeys().stream().anyMatch(fk -> fk.refTable().equals(t.name()));
                if (tPointsToOther || otherPointsToT) {
                    linked.add(other);
                }
            }
        }
        picked.addAll(linked);
        if (picked.isEmpty()) {
            picked.addAll(all); // nothing matched: fall back to the first tables, trimmed below
        }

        // Keep within both limits, in the order found (direct matches first).
        List<SchemaInfo.Table> result = new ArrayList<>();
        for (SchemaInfo.Table t : picked) {
            if (result.size() >= maxTables) {
                break;
            }
            result.add(t);
            if (SchemaPrompt.render(result).length() > maxChars && result.size() > 1) {
                result.remove(result.size() - 1);
                break;
            }
        }
        return result;
    }

    /** Lower-case words of 3+ letters, plus their singular form ("orders" also gives "order"). */
    static Set<String> words(String text) {
        Set<String> words = new LinkedHashSet<>();
        for (String w : text.toLowerCase(Locale.ROOT).split("[^a-z0-9_]+")) {
            if (w.length() >= 3) {
                words.add(w);
                if (w.endsWith("s") && w.length() > 3) {
                    words.add(w.substring(0, w.length() - 1));
                }
            }
        }
        return words;
    }

    private static boolean matches(String name, Set<String> words) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String part : n.split("_")) {
            if (words.contains(part) || (part.endsWith("s") && words.contains(part.substring(0, part.length() - 1)))) {
                return true;
            }
        }
        return words.contains(n);
    }
}
