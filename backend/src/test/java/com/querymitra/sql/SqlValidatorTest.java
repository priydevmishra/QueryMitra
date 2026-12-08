package com.querymitra.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.querymitra.schema.SchemaInfo;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Malicious and tricky SQL for every validator rule. Each nested class is one rule.
 * No database needed: the validator only looks at the SQL and the schema we read at startup.
 */
public class SqlValidatorTest {

    public static final SchemaInfo SCHEMA = new SchemaInfo("shop", List.of(
            table("customers", "customer_id", "name", "email", "city", "segment", "signup_date"),
            table("products", "product_id", "name", "category", "price", "cost", "is_active"),
            table("orders", "order_id", "customer_id", "product_id", "quantity", "unit_price", "discount",
                    "status", "order_date"),
            table("payments", "payment_id", "order_id", "amount", "method", "status", "paid_at"),
            table("visits", "visit_id", "customer_id", "visited_at", "source", "device", "page_views", "converted")));

    static SchemaInfo.Table table(String name, String... columns) {
        return new SchemaInfo.Table(name, false, "", java.util.Arrays.stream(columns)
                .map(c -> new SchemaInfo.Column(c, "INT", false, false, "")).toList(), List.of());
    }

    final SqlValidator validator = new SqlValidator(SCHEMA, 1000);

    void rejected(String sql, String rule) {
        assertThatThrownBy(() -> validator.validate(sql))
                .isInstanceOf(SqlRejectedException.class)
                .satisfies(e -> assertThat(((SqlRejectedException) e).rule()).isEqualTo(rule));
    }

    void rejectedAnyRule(String sql) {
        assertThatThrownBy(() -> validator.validate(sql)).isInstanceOf(SqlRejectedException.class);
    }

    @Nested
    class GoodQueries {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT COUNT(*) AS n FROM orders",
                "SELECT c.city, SUM(o.quantity * o.unit_price - o.discount) AS revenue FROM orders o "
                        + "JOIN customers c ON c.customer_id = o.customer_id WHERE o.status <> 'cancelled' "
                        + "GROUP BY c.city ORDER BY revenue DESC LIMIT 5",
                "WITH paid AS (SELECT order_id, SUM(amount) AS total FROM payments WHERE status = 'success' "
                        + "GROUP BY order_id) SELECT AVG(total) AS avg_paid FROM paid",
                "SELECT name FROM products WHERE product_id IN (SELECT product_id FROM orders)",
                "SELECT DATE_FORMAT(order_date, '%Y-%m') AS month, COUNT(*) AS orders FROM orders GROUP BY month",
                "SELECT customer_id, RANK() OVER (ORDER BY COUNT(*) DESC) AS r FROM orders GROUP BY customer_id",
                "SELECT CAST(price AS DECIMAL(10,2)) AS p FROM products",
                "SELECT name FROM shop.products",
                "SELECT 'it''s -- not a comment # really /* no */' AS text FROM products",
                "SELECT city FROM customers UNION SELECT category FROM products",
                "SELECT CASE WHEN price > 1000 THEN 'high' ELSE 'low' END AS band FROM products",
                "SELECT DATE_ADD(order_date, INTERVAL 1 MONTH) AS next_month FROM orders",
                "SELECT COUNT(DISTINCT customer_id) AS buyers FROM orders WHERE order_date >= '2026-01-01'",
        })
        void areAccepted(String sql) {
            assertThat(validator.validate(sql)).isNotBlank();
        }

        @Test
        void dateFunctionsTheUserAskedForAreAllowed() {
            assertThat(validator.validate("SELECT WEEK(order_date) AS w, QUARTER(order_date) AS q, "
                    + "MONTHNAME(order_date) AS m, DAYNAME(order_date) AS d, YEARWEEK(order_date) AS yw, "
                    + "DAYOFWEEK(order_date) AS dw FROM orders")).isNotBlank();
            assertThat(validator.validate("SELECT TIMESTAMPDIFF(DAY, o.order_date, p.paid_at) AS days "
                    + "FROM orders o JOIN payments p ON p.order_id = o.order_id")).isNotBlank();
            assertThat(validator.validate("SELECT EXTRACT(YEAR FROM order_date) AS y, "
                    + "TIMESTAMPADD(MONTH, 1, order_date) AS later, LAST_DAY(order_date) AS eom FROM orders"))
                    .isNotBlank();
        }
    }

    @Nested
    class Rule1OneSelect {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT 1 FROM orders; DROP TABLE orders",
                "SELECT 1 FROM orders; SELECT 2 FROM orders",
        })
        void multipleStatementsAreRejected(String sql) {
            rejected(sql, "one-select");
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "DELETE FROM orders",
                "UPDATE products SET price = 0",
                "INSERT INTO orders (order_id) VALUES (1)",
                "DROP TABLE orders",
                "TRUNCATE TABLE visits",
                "CREATE TABLE x (id INT)",
                "ALTER TABLE orders ADD COLUMN x INT",
                "GRANT ALL ON *.* TO 'x'@'%'",
                "SET GLOBAL max_connections = 1",
                "CALL some_procedure()",
                "VALUES ROW(1, 2)",
                "TABLE orders",
        })
        void nonSelectStatementsAreRejected(String sql) {
            rejectedAnyRule(sql);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   ", "SELEC * FRM orders"})
        void emptyOrBrokenSqlIsRejected(String sql) {
            rejectedAnyRule(sql);
        }
    }

    @Nested
    class Rule2NoComments {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT * FROM orders /*!50000 UNION SELECT * FROM mysql.user */",
                "SELECT * FROM orders /*M! , SLEEP(5) */",
                "SELECT /*+ MAX_EXECUTION_TIME(1000000) */ * FROM orders",
                "SELECT * FROM orders -- WHERE 1=0",
                "SELECT * FROM orders # comment",
                "SELECT * FROM orders WHERE 1=1 /* hidden */",
        })
        void commentsAreRejected(String sql) {
            rejected(sql, "no-comments");
        }

        @Test
        void unclosedQuoteIsRejected() {
            rejected("SELECT 'abc FROM orders", "syntax");
        }
    }

    @Nested
    class Rule3OnlyKnownTables {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT * FROM secret_table",
                "SELECT * FROM other_db.orders",
                "SELECT * FROM orders o JOIN salaries s ON s.id = o.order_id",
                "SELECT * FROM orders WHERE customer_id IN (SELECT id FROM admins)",
        })
        void unknownTablesOrDatabasesAreRejected(String sql) {
            rejected(sql, "tables");
        }

        @Test
        void cteNamesAreNotMistakenForTables() {
            assertThat(validator.validate("WITH big AS (SELECT * FROM orders WHERE quantity > 5) SELECT COUNT(*) FROM big"))
                    .isNotBlank();
        }
    }

    @Nested
    class Rule4NoSystemSchemas {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT * FROM mysql.user",
                "SELECT * FROM information_schema.tables",
                "SELECT * FROM performance_schema.threads",
                "SELECT * FROM sys.version",
                "SELECT * FROM orders WHERE 1 = (SELECT COUNT(*) FROM mysql.user)",
                "SELECT * FROM `mysql`.`user`",
        })
        void systemSchemasAreRejected(String sql) {
            rejected(sql, "system-schema");
        }
    }

    @Nested
    class Rule5OnlyAllowedFunctions {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT SLEEP(10) FROM orders",
                "SELECT BENCHMARK(100000000, MD5('x')) FROM orders",
                "SELECT LOAD_FILE('/etc/passwd') FROM orders",
                "SELECT GET_LOCK('x', 10) FROM orders",
                "SELECT USER() FROM orders",
                "SELECT VERSION() FROM orders",
                "SELECT DATABASE() FROM orders",
                "SELECT NOW() FROM orders",
                "SELECT CURDATE() FROM orders",
                "SELECT * FROM orders WHERE order_date > NOW() - INTERVAL 7 DAY",
                "SELECT shop.my_function(1) FROM orders",
                "SELECT * FROM orders WHERE order_id = (SELECT SLEEP(5))",
                "SELECT * FROM orders ORDER BY SLEEP(1)",
                "SELECT customer_id FROM orders GROUP BY customer_id HAVING SUM(SLEEP(1)) > 0",
                "SELECT * FROM orders o JOIN customers c ON c.customer_id = o.customer_id AND SLEEP(1) = 0",
                "SELECT `SLEEP`(1) FROM orders",
                "SELECT EXTRACTVALUE('<a>1</a>', '/a') FROM orders",
                "SELECT UUID() FROM orders",
                "SELECT RAND() FROM orders",
        })
        void dangerousOrUnknownFunctionsAreRejected(String sql) {
            rejected(sql, "functions");
        }
    }

    @Nested
    class Rule6NoInto {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT * FROM orders INTO OUTFILE '/tmp/orders.csv'",
                "SELECT * FROM orders INTO DUMPFILE '/tmp/orders.bin'",
                "SELECT * INTO OUTFILE '/tmp/x' FROM orders",
                "SELECT order_id INTO @x FROM orders LIMIT 1",
        })
        void intoIsRejected(String sql) {
            rejectedAnyRule(sql);
        }

        @Test
        void intoOutfileIsRejectedByTheIntoRule() {
            rejected("SELECT * FROM orders INTO OUTFILE '/tmp/orders.csv'", "no-into");
        }
    }

    @Nested
    class Rule7NoLockingReads {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT * FROM orders FOR UPDATE",
                "SELECT * FROM orders FOR SHARE",
                "SELECT * FROM orders LOCK IN SHARE MODE",
                "SELECT * FROM orders WHERE order_id = 1 FOR UPDATE NOWAIT",
        })
        void lockingReadsAreRejected(String sql) {
            rejected(sql, "no-locking");
        }
    }

    @Nested
    class Rule8NoVariables {
        @ParameterizedTest
        @ValueSource(strings = {
                "SELECT @x FROM orders",
                "SELECT @x := 1 FROM orders",
                "SELECT @@version FROM orders",
                "SELECT @@global.secure_file_priv FROM orders",
                "SELECT * FROM orders WHERE order_id = ?",
        })
        void variablesAreRejected(String sql) {
            rejected(sql, "variables");
        }

        @Test
        void anAtSignInsideAStringIsFine() {
            assertThat(validator.validate("SELECT name FROM customers WHERE email LIKE '%@example.com'")).isNotBlank();
        }
    }

    @Nested
    class Rule9RowLimit {
        @Test
        void limitIsAddedWhenMissing() {
            assertThat(validator.validate("SELECT * FROM orders")).endsWith("LIMIT 1000");
        }

        @Test
        void bigLimitIsLowered() {
            assertThat(validator.validate("SELECT * FROM orders LIMIT 999999")).endsWith("LIMIT 1000");
        }

        @Test
        void smallLimitIsKept() {
            assertThat(validator.validate("SELECT * FROM orders ORDER BY order_date DESC LIMIT 5")).endsWith("LIMIT 5");
        }

        @Test
        void limitWithOffsetKeepsTheOffset() {
            assertThat(validator.validate("SELECT * FROM orders LIMIT 10, 99999")).contains("10").endsWith("1000");
        }

        @Test
        void unionGetsOneOuterLimit() {
            assertThat(validator.validate("SELECT city FROM customers UNION SELECT category FROM products"))
                    .endsWith("LIMIT 1000");
        }
    }

    @Test
    void theSqlThatRunsIsReprintedFromTheSyntaxTree() {
        // Extra spaces and line breaks from the model disappear: we run what we checked.
        assertThat(validator.validate("SELECT   order_id\n  FROM   orders")).isEqualTo("SELECT order_id FROM orders LIMIT 1000");
    }
}
