package com.querymitra.glossary;

import com.querymitra.schema.StartupFailedException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Business terms the user defines, like "revenue" or "active customer", read from a plain text file:
 * <pre>
 * # comment
 * revenue: quantity * unit_price - discount, for orders that are not cancelled or returned
 * </pre>
 * The text goes to the SQL Writer and the Verifier as data. It can explain words, but it can never
 * change the safety rules: those are enforced in Java, whatever the text says.
 */
public record Glossary(List<Term> terms) {

    static final int MAX_FILE_BYTES = 20_000;
    static final int MAX_TERMS = 100;
    static final int MAX_TERM_LENGTH = 60;
    static final int MAX_DEFINITION_LENGTH = 500;

    public record Term(String name, String definition) {
    }

    public static final Glossary EMPTY = new Glossary(List.of());

    public Glossary {
        terms = List.copyOf(terms);
    }

    /** Thrown when the glossary file is missing or has a mistake. Startup stops with this message. */
    public static class InvalidGlossaryException extends StartupFailedException {
        public InvalidGlossaryException(String message) {
            super(message, "Fix the glossary file named by QM_GLOSSARY_FILE in .env, or leave QM_GLOSSARY_FILE empty.");
        }
    }

    public static Glossary load(Path file) {
        try {
            if (Files.size(file) > MAX_FILE_BYTES) {
                throw new InvalidGlossaryException("The glossary file " + file + " is larger than "
                        + MAX_FILE_BYTES + " bytes. Keep only the terms people really use.");
            }
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new InvalidGlossaryException("Could not read the glossary file " + file + ": " + e.getMessage());
        }
    }

    public static Glossary parse(String text) {
        List<Term> terms = new ArrayList<>();
        String[] lines = text.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int colon = line.indexOf(':');
            String name = colon < 0 ? "" : line.substring(0, colon).strip();
            String definition = colon < 0 ? "" : line.substring(colon + 1).strip();
            int lineNo = i + 1;
            if (name.isEmpty() || definition.isEmpty()) {
                throw new InvalidGlossaryException("Glossary line " + lineNo
                        + ": write it as \"term: definition\".");
            }
            if (name.length() > MAX_TERM_LENGTH || definition.length() > MAX_DEFINITION_LENGTH) {
                throw new InvalidGlossaryException("Glossary line " + lineNo + ": a term can have at most "
                        + MAX_TERM_LENGTH + " characters and a definition at most " + MAX_DEFINITION_LENGTH + ".");
            }
            terms.add(new Term(name, definition));
        }
        if (terms.size() > MAX_TERMS) {
            throw new InvalidGlossaryException("The glossary has " + terms.size() + " terms; the limit is " + MAX_TERMS + ".");
        }
        return new Glossary(terms);
    }

    public boolean isEmpty() {
        return terms.isEmpty();
    }

    /** The text for the prompt: one "- term: definition" line per term. */
    public String render() {
        StringBuilder sb = new StringBuilder();
        terms.forEach(t -> sb.append("- ").append(t.name()).append(": ").append(t.definition()).append('\n'));
        return sb.toString().strip();
    }

    /** Terms whose name appears in the text as a whole word, ignoring case. */
    public List<Term> usedIn(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return terms.stream()
                .filter(t -> Pattern.compile("\\b" + Pattern.quote(t.name().toLowerCase(Locale.ROOT)) + "\\b")
                        .matcher(lower).find())
                .toList();
    }
}
