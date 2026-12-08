package com.querymitra.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GlossaryTest {

    @Test
    void readsTermsAndSkipsCommentsAndBlankLines() {
        Glossary g = Glossary.parse("""
                # comment

                revenue: quantity * unit_price - discount
                Active Customer : ordered in the last 90 days
                """);
        assertThat(g.terms()).containsExactly(
                new Glossary.Term("revenue", "quantity * unit_price - discount"),
                new Glossary.Term("Active Customer", "ordered in the last 90 days"));
        assertThat(g.render()).isEqualTo("- revenue: quantity * unit_price - discount\n"
                + "- Active Customer: ordered in the last 90 days");
    }

    @Test
    void definitionMayContainColons() {
        assertThat(Glossary.parse("late order: shipped after 18:00").terms().getFirst().definition())
                .isEqualTo("shipped after 18:00");
    }

    @Test
    void findsTermsUsedInAQuestionAsWholeWords() {
        Glossary g = Glossary.parse("revenue: a\nactive customer: b\nAOV: c");
        assertThat(g.usedIn("Total REVENUE per active customer?")).extracting(Glossary.Term::name)
                .containsExactly("revenue", "active customer");
        assertThat(g.usedIn("revenues by city")).isEmpty(); // whole words only
        assertThat(g.usedIn("aov last month")).extracting(Glossary.Term::name).containsExactly("AOV");
    }

    @Test
    void explainsMistakesWithTheLineNumber() {
        assertThatThrownBy(() -> Glossary.parse("revenue: x\nno colon here"))
                .isInstanceOf(Glossary.InvalidGlossaryException.class).hasMessageContaining("line 2");
        assertThatThrownBy(() -> Glossary.parse("revenue:"))
                .isInstanceOf(Glossary.InvalidGlossaryException.class);
        assertThatThrownBy(() -> Glossary.parse("x: " + "y".repeat(501)))
                .isInstanceOf(Glossary.InvalidGlossaryException.class).hasMessageContaining("at most");
    }

    @Test
    void limitsTheNumberOfTermsAndFileSize(@TempDir Path dir) throws Exception {
        assertThatThrownBy(() -> Glossary.parse("t: d\n".repeat(101)))
                .isInstanceOf(Glossary.InvalidGlossaryException.class).hasMessageContaining("limit is 100");
        Path big = dir.resolve("big.txt");
        Files.writeString(big, "#".repeat(20_001));
        assertThatThrownBy(() -> Glossary.load(big)).isInstanceOf(Glossary.InvalidGlossaryException.class);
    }

    @Test
    void missingFileStopsStartupWithAClearMessage() {
        assertThatThrownBy(() -> GlossaryConfig.resolve("no-such-glossary.txt"))
                .isInstanceOf(Glossary.InvalidGlossaryException.class).hasMessageContaining("does not exist");
    }

    @Test
    void theIncludedSampleGlossaryIsValid() {
        Glossary g = Glossary.load(GlossaryConfig.resolve("glossary.txt")); // tests run in backend/, found in ../
        assertThat(g.terms()).extracting(Glossary.Term::name).contains("revenue");
    }
}
