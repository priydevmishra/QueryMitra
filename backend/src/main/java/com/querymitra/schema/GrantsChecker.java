package com.querymitra.schema;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides whether a MySQL user's grants are safe for QueryMitra.
 *
 * <p>This is an allowlist: only the grants below pass, and anything else is refused.
 * <ul>
 *   <li>{@code GRANT USAGE ON *.*} (USAGE means "no privileges")
 *   <li>{@code SELECT} and {@code SHOW VIEW} on the configured database, or on its tables
 * </ul>
 * Roles, proxy grants, column or routine grants, {@code WITH GRANT OPTION} and any line we
 * don't recognise are refused.
 *
 * <p>This class only looks at text, so it is easy to unit test. {@link StartupCheck} fetches
 * the text from MySQL.
 */
public final class GrantsChecker {

    private static final Set<String> ALLOWED_ON_DATABASE = Set.of("SELECT", "SHOW VIEW");

    /** A quoted name: `name` or 'name'. */
    private static final String NAME = "(?:`[^`]*`|'[^']*')";

    /** GRANT <privileges> ON <db>.<table> TO <user>@<host> */
    private static final Pattern PRIVILEGE_GRANT = Pattern.compile(
            "^GRANT (?<privs>.+?) ON (?<db>`[^`]*`|\\*)\\.(?<table>`[^`]*`|\\*) TO " + NAME + "@" + NAME + "$");

    /** GRANT `role`@`host`, ... TO <user>@<host> */
    private static final Pattern ROLE_GRANT = Pattern.compile(
            "^GRANT " + NAME + "@" + NAME + "(?:\\s*,\\s*" + NAME + "@" + NAME + ")* TO .+$");

    private GrantsChecker() {
    }

    /**
     * Returns a list of problems. An empty list means the user is safe.
     *
     * @param grants         lines from {@code SHOW GRANTS FOR CURRENT_USER()}
     * @param database       the configured database name
     * @param currentRole    result of {@code SELECT CURRENT_ROLE()} ("NONE" when no role is active)
     * @param mandatoryRoles value of {@code @@mandatory_roles} (roles every user gets)
     */
    public static List<String> findProblems(
            List<String> grants, String database, String currentRole, String mandatoryRoles) {

        List<String> problems = new ArrayList<>();
        boolean canSelect = false;

        for (String raw : grants) {
            String line = raw.trim();

            if (line.endsWith("WITH GRANT OPTION")) {
                problems.add("Can give its privileges to others (WITH GRANT OPTION): " + line);
                continue;
            }
            if (ROLE_GRANT.matcher(line).matches()) {
                problems.add("Has a role. Roles are not allowed: " + line);
                continue;
            }
            if (line.startsWith("GRANT PROXY")) {
                problems.add("Has a PROXY grant: " + line);
                continue;
            }

            Matcher m = PRIVILEGE_GRANT.matcher(line);
            if (!m.matches()) {
                problems.add("Unrecognised grant, refusing to be safe: " + line);
                continue;
            }

            List<String> privileges = Arrays.stream(m.group("privs").split(","))
                    .map(p -> p.trim().toUpperCase())
                    .toList();
            String db = m.group("db");
            String table = m.group("table");

            if (privileges.stream().anyMatch(p -> p.contains("("))) {
                problems.add("Has column-level grants, which are not allowed: " + line);
            } else if (db.equals("*")) {
                // Global level: only USAGE (no privileges) is fine.
                if (!privileges.equals(List.of("USAGE"))) {
                    problems.add("Has global privileges " + privileges + ": " + line);
                }
            } else if (!unquote(db).equals(database)) {
                problems.add("Has privileges on another database " + db + ": " + line);
            } else if (!ALLOWED_ON_DATABASE.containsAll(privileges)) {
                List<String> extra = privileges.stream().filter(p -> !ALLOWED_ON_DATABASE.contains(p)).toList();
                problems.add("Has privileges beyond SELECT and SHOW VIEW " + extra
                        + " on " + db + "." + table + ": " + line);
            } else if (privileges.contains("SELECT")) {
                canSelect = true;
            }
        }

        if (currentRole != null && !currentRole.isBlank() && !currentRole.equalsIgnoreCase("NONE")) {
            problems.add("A role is active for this session: " + currentRole);
        }
        if (mandatoryRoles != null && !mandatoryRoles.isBlank()) {
            problems.add("The server gives every user these mandatory roles: " + mandatoryRoles);
        }
        if (problems.isEmpty() && !canSelect) {
            problems.add("The user has no SELECT privilege on database `" + database + "`.");
        }
        return problems;
    }

    private static String unquote(String name) {
        return name.substring(1, name.length() - 1).replace("``", "`");
    }
}
