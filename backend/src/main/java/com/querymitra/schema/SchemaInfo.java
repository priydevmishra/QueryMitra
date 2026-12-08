package com.querymitra.schema;

import java.util.List;

/** What we know about the database: its tables, columns, keys and comments. No row data. */
public record SchemaInfo(String database, List<Table> tables) {

    public record Table(
            String name,
            boolean isView,
            String comment,
            List<Column> columns,
            List<ForeignKey> foreignKeys) {
    }

    public record Column(
            String name,
            String type,
            boolean nullable,
            boolean primaryKey,
            String comment) {
    }

    /** {@code column} in this table points to {@code refTable.refColumn}. */
    public record ForeignKey(String column, String refTable, String refColumn) {
    }
}
