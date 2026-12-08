package com.querymitra.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DbSettingsTest {

    private static DbSettings settings(int queryTimeoutSeconds, SslMode mode) {
        return new DbSettings("db.example.com", 3306, "shop", "ro", "secret-pw", mode, null,
                5000, queryTimeoutSeconds, 1000);
    }

    @Test
    void socketTimeoutIsAlwaysLongerThanQueryTimeout() {
        for (int seconds : new int[] {1, 15, 60, 600}) {
            assertThat(settings(seconds, SslMode.VERIFY_IDENTITY).socketTimeoutMs()).isGreaterThan(seconds * 1000);
        }
    }

    @Test
    void tlsDefaultsToVerifyIdentity() {
        assertThat(settings(15, null).sslMode()).isEqualTo(SslMode.VERIFY_IDENTITY);
    }

    @Test
    void passwordIsNeverPrinted() {
        assertThat(settings(15, null).toString()).doesNotContain("secret-pw");
    }

    @Test
    void missingPasswordGivesAClearMessage() {
        assertThatThrownBy(() -> new DbSettings("h", 3306, "shop", "ro", "", null, null, 5000, 15, 1000))
                .hasMessageContaining("DB_PASSWORD is not set");
    }
}
