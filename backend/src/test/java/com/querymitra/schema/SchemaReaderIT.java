package com.querymitra.schema;

import static org.assertj.core.api.Assertions.assertThat;

import com.querymitra.SampleDatabase;
import com.querymitra.config.DataSourceConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;

class SchemaReaderIT {

    @Test
    void readsTablesColumnsKeysAndComments() {
        try (HikariDataSource pool = DataSourceConfig.create(SampleDatabase.readOnly())) {
            SchemaInfo schema = new SchemaReader(pool).read("shop");

            assertThat(schema.tables()).extracting(SchemaInfo.Table::name)
                    .containsExactly("customers", "orders", "payments", "products", "visits");

            SchemaInfo.Table orders = schema.tables().stream()
                    .filter(t -> t.name().equals("orders")).findFirst().orElseThrow();
            assertThat(orders.comment()).isEqualTo("One row per order");
            assertThat(orders.columns()).first().satisfies(c -> {
                assertThat(c.name()).isEqualTo("order_id");
                assertThat(c.primaryKey()).isTrue();
                assertThat(c.type()).isEqualTo("int");
            });
            assertThat(orders.columns()).anySatisfy(c -> {
                assertThat(c.name()).isEqualTo("status");
                assertThat(c.type()).startsWith("enum('placed'");
                assertThat(c.comment()).isEqualTo("Current order status");
            });
            assertThat(orders.foreignKeys()).containsExactlyInAnyOrder(
                    new SchemaInfo.ForeignKey("customer_id", "customers", "customer_id"),
                    new SchemaInfo.ForeignKey("product_id", "products", "product_id"));

            SchemaInfo.Table visits = schema.tables().stream()
                    .filter(t -> t.name().equals("visits")).findFirst().orElseThrow();
            assertThat(visits.columns()).anySatisfy(c -> {
                assertThat(c.name()).isEqualTo("customer_id");
                assertThat(c.nullable()).isTrue();
            });
        }
    }
}
