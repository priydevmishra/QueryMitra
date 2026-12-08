package com.querymitra.schema;

import static org.assertj.core.api.Assertions.assertThat;

import com.querymitra.SampleDatabase;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** Runs the grants check against real MySQL users with different privileges. */
class GrantsLiveIT {

    @BeforeAll
    static void createTestUsers() throws SQLException {
        try (Connection c = SampleDatabase.connect("root", SampleDatabase.ROOT_PASSWORD);
             Statement st = c.createStatement()) {
            st.execute("CREATE USER IF NOT EXISTS 'writer'@'%' IDENTIFIED BY 'pw'");
            st.execute("GRANT SELECT, INSERT ON shop.* TO 'writer'@'%'");
            st.execute("CREATE USER IF NOT EXISTS 'filer'@'%' IDENTIFIED BY 'pw'");
            st.execute("GRANT SELECT ON shop.* TO 'filer'@'%'");
            st.execute("GRANT FILE ON *.* TO 'filer'@'%'");
            st.execute("CREATE ROLE IF NOT EXISTS 'reader_role'");
            st.execute("GRANT SELECT ON shop.* TO 'reader_role'");
            st.execute("CREATE USER IF NOT EXISTS 'roleuser'@'%' IDENTIFIED BY 'pw'");
            st.execute("GRANT 'reader_role' TO 'roleuser'@'%'");
            st.execute("SET DEFAULT ROLE 'reader_role' TO 'roleuser'@'%'");
        }
    }

    private static List<String> problemsFor(String user, String password) throws SQLException {
        try (Connection c = SampleDatabase.connect(user, password)) {
            JdbcClient jdbc = JdbcClient.create(new SingleConnectionDataSource(c, true));
            return GrantsChecker.findProblems(
                    jdbc.sql("SHOW GRANTS FOR CURRENT_USER()").query(String.class).list(),
                    "shop",
                    jdbc.sql("SELECT CURRENT_ROLE()").query(String.class).single(),
                    jdbc.sql("SELECT @@mandatory_roles").query(String.class).single());
        }
    }

    @Test
    void sampleReadOnlyUserPasses() throws SQLException {
        assertThat(problemsFor(SampleDatabase.RO_USER, SampleDatabase.RO_PASSWORD)).isEmpty();
    }

    @Test
    void rootIsRefused() throws SQLException {
        assertThat(problemsFor("root", SampleDatabase.ROOT_PASSWORD)).isNotEmpty();
    }

    @Test
    void userWhoCanInsertIsRefused() throws SQLException {
        assertThat(problemsFor("writer", "pw")).anyMatch(p -> p.contains("INSERT"));
    }

    @Test
    void userWithFilePrivilegeIsRefused() throws SQLException {
        assertThat(problemsFor("filer", "pw")).anyMatch(p -> p.contains("FILE"));
    }

    @Test
    void userWithARoleIsRefused() throws SQLException {
        assertThat(problemsFor("roleuser", "pw")).anyMatch(p -> p.contains("role"));
    }
}
