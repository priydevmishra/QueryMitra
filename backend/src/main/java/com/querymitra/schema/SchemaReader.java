package com.querymitra.schema;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Reads the schema of the configured database from MySQL's information_schema.
 *
 * <p>The read-only user can see information_schema rows only for tables it may SELECT from, so
 * this never reveals tables the user can't query anyway.
 */
public class SchemaReader {

    private final JdbcClient jdbc;

    public SchemaReader(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    public SchemaInfo read(String database) {
        // 1. Columns, grouped by table, in their defined order.
        Map<String, List<SchemaInfo.Column>> columnsByTable = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_KEY, COLUMN_COMMENT
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = ?
                ORDER BY TABLE_NAME, ORDINAL_POSITION
                """)
                .param(database)
                .query(rs -> {
                    columnsByTable.computeIfAbsent(rs.getString("TABLE_NAME"), t -> new ArrayList<>())
                            .add(new SchemaInfo.Column(
                                    rs.getString("COLUMN_NAME"),
                                    rs.getString("COLUMN_TYPE"),
                                    "YES".equals(rs.getString("IS_NULLABLE")),
                                    "PRI".equals(rs.getString("COLUMN_KEY")),
                                    rs.getString("COLUMN_COMMENT")));
                });

        // 2. Foreign keys, grouped by table.
        Map<String, List<SchemaInfo.ForeignKey>> fksByTable = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT TABLE_NAME, COLUMN_NAME, REFERENCED_TABLE_NAME, REFERENCED_COLUMN_NAME
                FROM information_schema.KEY_COLUMN_USAGE
                WHERE TABLE_SCHEMA = ? AND REFERENCED_TABLE_NAME IS NOT NULL
                ORDER BY TABLE_NAME, COLUMN_NAME
                """)
                .param(database)
                .query(rs -> {
                    fksByTable.computeIfAbsent(rs.getString("TABLE_NAME"), t -> new ArrayList<>())
                            .add(new SchemaInfo.ForeignKey(
                                    rs.getString("COLUMN_NAME"),
                                    rs.getString("REFERENCED_TABLE_NAME"),
                                    rs.getString("REFERENCED_COLUMN_NAME")));
                });

        // 3. Tables and views, with their comments.
        List<SchemaInfo.Table> tables = jdbc.sql("""
                SELECT TABLE_NAME, TABLE_TYPE, TABLE_COMMENT
                FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = ?
                ORDER BY TABLE_NAME
                """)
                .param(database)
                .query((rs, rowNum) -> {
                    String name = rs.getString("TABLE_NAME");
                    boolean isView = "VIEW".equals(rs.getString("TABLE_TYPE"));
                    return new SchemaInfo.Table(
                            name,
                            isView,
                            isView ? "" : rs.getString("TABLE_COMMENT"),
                            columnsByTable.getOrDefault(name, List.of()),
                            fksByTable.getOrDefault(name, List.of()));
                })
                .list();

        return new SchemaInfo(database, tables);
    }
}
