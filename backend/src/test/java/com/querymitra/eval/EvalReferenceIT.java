package com.querymitra.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.querymitra.SampleDatabase;
import com.querymitra.config.DataSourceConfig;
import com.querymitra.schema.SchemaInfo;
import com.querymitra.schema.SchemaReader;
import com.querymitra.sql.QueryResult;
import com.querymitra.sql.QueryRunner;
import com.querymitra.sql.SqlValidator;
import com.zaxxer.hikari.HikariDataSource;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Checks the evaluation file itself, without any LLM: every reference query passes our own validator,
 * runs as the read-only user, and gives exactly the expected rows. So the expected answers are proven
 * against the real sample data, not typed in by hand.
 */
class EvalReferenceIT {

    static HikariDataSource dataSource;
    static QueryRunner runner;
    static SqlValidator validator;
    static final List<EvalCase> CASES = EvalCase.load();

    @BeforeAll
    static void connect() {
        dataSource = DataSourceConfig.create(SampleDatabase.readOnly());
        runner = new QueryRunner(dataSource, SampleDatabase.readOnly());
        SchemaInfo schema = new SchemaReader(dataSource).read("shop");
        validator = new SqlValidator(schema, 1000);
    }

    @AfterAll
    static void close() {
        dataSource.close();
    }

    @Test
    void thereAre30UniqueQuestionsAndSomeAreAmbiguous() {
        assertThat(CASES).hasSize(30);
        Set<String> ids = new HashSet<>();
        CASES.forEach(c -> assertThat(ids.add(c.id())).as("duplicate id " + c.id()).isTrue());
        assertThat(CASES.stream().filter(EvalCase::ambiguous).count()).isGreaterThanOrEqualTo(8);
    }

    @Test
    void everyReferenceQueryGivesTheExpectedRows() {
        for (EvalCase c : CASES) {
            QueryResult result = runner.run(validator.validate(c.sql()));
            assertThat(ResultMatcher.matches(c.expected(), result.rows()))
                    .as("%s: expected %s but the reference SQL gave %s", c.id(), c.expected(), result.rows())
                    .isTrue();
            assertThat(result.columns()).as(c.id()).hasSize(c.expected().getFirst().size());
        }
    }
}
