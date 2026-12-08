package com.querymitra.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GrantsCheckerTest {

    private static final String USAGE = "GRANT USAGE ON *.* TO `querymitra_ro`@`%`";

    private static List<String> check(String... grants) {
        return GrantsChecker.findProblems(List.of(grants), "shop", "NONE", "");
    }

    @Test
    void selectAndShowViewOnTheDatabaseIsAllowed() {
        assertThat(check(USAGE, "GRANT SELECT, SHOW VIEW ON `shop`.* TO `querymitra_ro`@`%`")).isEmpty();
    }

    @Test
    void selectOnlyIsAllowed() {
        assertThat(check(USAGE, "GRANT SELECT ON `shop`.* TO `querymitra_ro`@`%`")).isEmpty();
    }

    @Test
    void selectOnSingleTablesIsAllowed() {
        assertThat(check(USAGE,
                "GRANT SELECT ON `shop`.`orders` TO `querymitra_ro`@`%`",
                "GRANT SELECT ON `shop`.`customers` TO `querymitra_ro`@`%`")).isEmpty();
    }

    @Test
    void noSelectAtAllIsRefused() {
        assertThat(check(USAGE)).singleElement().asString().contains("no SELECT");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "GRANT SELECT, INSERT ON `shop`.* TO `u`@`%`",
            "GRANT SELECT, UPDATE ON `shop`.* TO `u`@`%`",
            "GRANT DELETE ON `shop`.* TO `u`@`%`",
            "GRANT CREATE, DROP, ALTER ON `shop`.* TO `u`@`%`",
            "GRANT CREATE TEMPORARY TABLES ON `shop`.* TO `u`@`%`",
            "GRANT LOCK TABLES ON `shop`.* TO `u`@`%`",
            "GRANT EXECUTE ON `shop`.* TO `u`@`%`",
            "GRANT ALL PRIVILEGES ON `shop`.* TO `u`@`%`",
            "GRANT INSERT ON `shop`.`orders` TO `u`@`%`",
    })
    void writeOrAdminPrivilegesOnTheDatabaseAreRefused(String grant) {
        assertThat(check(USAGE, grant)).singleElement().asString().contains("beyond SELECT");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "GRANT SELECT ON *.* TO `u`@`%`",
            "GRANT FILE ON *.* TO `u`@`%`",
            "GRANT PROCESS ON *.* TO `u`@`%`",
            "GRANT SUPER ON *.* TO `u`@`%`",
            "GRANT USAGE, RELOAD ON *.* TO `u`@`%`",
            "GRANT ALL PRIVILEGES ON *.* TO `u`@`%`",
            "GRANT SYSTEM_VARIABLES_ADMIN ON *.* TO `u`@`%`",
            "GRANT BACKUP_ADMIN,CONNECTION_ADMIN ON *.* TO `u`@`%`",
    })
    void globalPrivilegesAreRefused(String grant) {
        assertThat(check(grant, "GRANT SELECT ON `shop`.* TO `u`@`%`"))
                .singleElement().asString().contains("global privileges");
    }

    @Test
    void privilegesOnAnotherDatabaseAreRefused() {
        assertThat(check(USAGE, "GRANT SELECT ON `shop`.* TO `u`@`%`", "GRANT SELECT ON `hr`.* TO `u`@`%`"))
                .singleElement().asString().contains("another database");
    }

    @Test
    void wildcardDatabaseNamesAreRefused() {
        assertThat(check(USAGE, "GRANT SELECT ON `shop%`.* TO `u`@`%`")).anyMatch(p -> p.contains("another database"));
    }

    @Test
    void grantOptionIsRefused() {
        assertThat(check(USAGE, "GRANT SELECT ON `shop`.* TO `u`@`%` WITH GRANT OPTION"))
                .anyMatch(p -> p.contains("GRANT OPTION"));
    }

    @Test
    void grantedRolesAreRefused() {
        assertThat(check(USAGE, "GRANT SELECT ON `shop`.* TO `u`@`%`", "GRANT `analyst`@`%` TO `u`@`%`"))
                .singleElement().asString().contains("role");
    }

    @Test
    void anActiveRoleIsRefused() {
        List<String> grants = List.of(USAGE, "GRANT SELECT ON `shop`.* TO `u`@`%`");
        assertThat(GrantsChecker.findProblems(grants, "shop", "`analyst`@`%`", ""))
                .singleElement().asString().contains("role is active");
    }

    @Test
    void mandatoryRolesAreRefused() {
        List<String> grants = List.of(USAGE, "GRANT SELECT ON `shop`.* TO `u`@`%`");
        assertThat(GrantsChecker.findProblems(grants, "shop", "NONE", "`everyone`@`%`"))
                .singleElement().asString().contains("mandatory roles");
    }

    @Test
    void proxyGrantsAreRefused() {
        assertThat(check(USAGE, "GRANT SELECT ON `shop`.* TO `u`@`%`", "GRANT PROXY ON ``@`` TO `u`@`%`"))
                .singleElement().asString().contains("PROXY");
    }

    @Test
    void columnLevelGrantsAreRefused() {
        assertThat(check(USAGE, "GRANT SELECT (`email`) ON `shop`.`customers` TO `u`@`%`"))
                .anyMatch(p -> p.contains("column-level"));
    }

    @Test
    void routineGrantsAreRefusedAsUnrecognised() {
        assertThat(check(USAGE, "GRANT SELECT ON `shop`.* TO `u`@`%`",
                "GRANT EXECUTE ON PROCEDURE `shop`.`cleanup` TO `u`@`%`"))
                .singleElement().asString().contains("Unrecognised");
    }

    @Test
    void unknownLinesAreRefused() {
        assertThat(check(USAGE, "GRANT SELECT ON `shop`.* TO `u`@`%`", "something new in MySQL 10"))
                .singleElement().asString().contains("Unrecognised");
    }
}
