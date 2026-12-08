package com.querymitra.chart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.querymitra.sql.QueryResult;
import com.querymitra.sql.QueryResult.ColumnInfo;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Safe and malicious Vega-Lite specs. */
class ChartSpecValidatorTest {

    static final List<ColumnInfo> COLUMNS = List.of(
            new ColumnInfo("city", "VARCHAR", QueryResult.Kind.TEXT),
            new ColumnInfo("revenue", "DECIMAL", QueryResult.Kind.NUMBER),
            new ColumnInfo("month", "VARCHAR", QueryResult.Kind.TEXT));

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\",\"sort\":\"-y\"},\"y\":{\"field\":\"revenue\",\"type\":\"quantitative\"}}}",
            "{\"mark\":{\"type\":\"line\",\"point\":true},\"encoding\":{\"x\":{\"field\":\"month\",\"type\":\"ordinal\"},\"y\":{\"field\":\"revenue\",\"type\":\"quantitative\",\"axis\":{\"title\":\"Revenue (INR)\"}}},\"title\":\"Revenue by month\"}",
            "{\"mark\":\"arc\",\"encoding\":{\"theta\":{\"field\":\"revenue\",\"type\":\"quantitative\"},\"color\":{\"field\":\"city\",\"type\":\"nominal\"},\"tooltip\":[{\"field\":\"city\",\"type\":\"nominal\"},{\"field\":\"revenue\",\"type\":\"quantitative\"}]}}",
            "{\"$schema\":\"https://vega.github.io/schema/vega-lite/v6.json\",\"mark\":\"point\",\"encoding\":{\"x\":{\"field\":\"revenue\",\"type\":\"quantitative\"},\"y\":{\"aggregate\":\"count\",\"type\":\"quantitative\"}}}",
    })
    void safeSpecsPass(String spec) {
        assertThat(ChartSpecValidator.validate(spec, COLUMNS).has("$schema")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // loading data from elsewhere
            "{\"data\":{\"url\":\"https://evil.example/steal.json\"},\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"}}}",
            "{\"data\":{\"values\":[{\"city\":\"fake\"}]},\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"}}}",
            "{\"datasets\":{\"a\":[]},\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"}}}",
            // expressions
            "{\"transform\":[{\"calculate\":\"datum.revenue * 2\",\"as\":\"x\"}],\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"}}}",
            "{\"params\":[{\"name\":\"p\",\"expr\":\"alert(1)\"}],\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"}}}",
            "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\",\"axis\":{\"labelExpr\":\"datum.label\"}}}}",
            "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\",\"title\":{\"expr\":\"x\"}}}}",
            // links and images
            "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"},\"href\":{\"field\":\"city\"}}}",
            "{\"mark\":\"image\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"},\"url\":{\"field\":\"city\"}}}",
            "{\"mark\":\"bar\",\"title\":\"see https://evil.example\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"}}}",
            "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\",\"title\":\"javascript:alert(1)\"}}}",
            // columns that don't exist, unknown settings, broken JSON
            "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"password\",\"type\":\"nominal\"}}}",
            "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"}},\"config\":{\"background\":\"red\"}}",
            "{\"mark\":\"bar\",\"encoding\":{}}",
            "{\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\"}}}",
            "{\"mark\":\"bar\",\"encoding\":{\"x\":{\"field\":\"city\",\"type\":\"nominal\",\"scale\":{\"domain\":[0,1]}}}}",
            "[1,2,3]",
            "not json",
    })
    void unsafeOrBrokenSpecsAreRejected(String spec) {
        assertThatThrownBy(() -> ChartSpecValidator.validate(spec, COLUMNS))
                .isInstanceOf(ChartSpecValidator.InvalidChartException.class);
    }
}
