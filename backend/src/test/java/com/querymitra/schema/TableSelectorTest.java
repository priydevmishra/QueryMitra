package com.querymitra.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TableSelectorTest {

    static SchemaInfo.Table table(String name, List<SchemaInfo.ForeignKey> fks, String... columns) {
        List<SchemaInfo.Column> cols = new ArrayList<>();
        for (String c : columns) {
            cols.add(new SchemaInfo.Column(c, "INT", false, false, ""));
        }
        return new SchemaInfo.Table(name, false, "", cols, fks);
    }

    /** 3 real tables plus 60 filler tables: too big to send everything. */
    static SchemaInfo bigSchema() {
        List<SchemaInfo.Table> tables = new ArrayList<>();
        tables.add(table("customers", List.of(), "customer_id", "name", "city"));
        tables.add(table("orders", List.of(new SchemaInfo.ForeignKey("customer_id", "customers", "customer_id")),
                "order_id", "customer_id", "amount"));
        tables.add(table("payments", List.of(new SchemaInfo.ForeignKey("order_id", "orders", "order_id")),
                "payment_id", "order_id", "method"));
        for (int i = 0; i < 60; i++) {
            tables.add(table("audit_log_" + i, List.of(), "id", "event"));
        }
        return new SchemaInfo("shop", tables);
    }

    @Test
    void smallSchemaIsSentWhole() {
        SchemaInfo small = new SchemaInfo("shop", bigSchema().tables().subList(0, 3));
        assertThat(new TableSelector(40, 12000).select(small, "anything")).hasSize(3);
    }

    @Test
    void bigSchemaKeepsMatchingTablesAndTheirForeignKeyNeighbours() {
        List<SchemaInfo.Table> picked = new TableSelector(40, 12000).select(bigSchema(), "Total amount of orders by city");
        assertThat(picked).extracting(SchemaInfo.Table::name)
                .contains("orders", "customers", "payments")
                .doesNotContain("audit_log_1");
    }

    @Test
    void neverMoreThanTheMaximumTables() {
        assertThat(new TableSelector(5, 12000).select(bigSchema(), "event")).hasSizeLessThanOrEqualTo(5);
    }

    @Test
    void pluralWordsMatchSingularNames() {
        assertThat(TableSelector.words("Which customers paid")).contains("customers", "customer", "paid");
    }
}
