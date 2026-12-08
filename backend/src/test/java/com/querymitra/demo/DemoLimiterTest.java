package com.querymitra.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DemoLimiterTest {

    /** A clock the test can move forward. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-08T10:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    final TestClock clock = new TestClock();

    DemoLimiter limiter(int perClient, int perDay) {
        return new DemoLimiter(new DemoSettings(true, perClient, perDay, ""), clock);
    }

    @Test
    void eachVisitorGetsTheirQuestions() {
        DemoLimiter limiter = limiter(3, 100);
        assertThat(limiter.tryAsk("1.1.1.1", "device-aaaa").remaining()).isEqualTo(2);
        assertThat(limiter.tryAsk("1.1.1.1", "device-aaaa").remaining()).isEqualTo(1);
        assertThat(limiter.tryAsk("1.1.1.1", "device-aaaa").remaining()).isZero();

        DemoLimiter.Decision fourth = limiter.tryAsk("1.1.1.1", "device-aaaa");
        assertThat(fourth.allowed()).isFalse();
        assertThat(fourth.message()).contains("3 demo questions");

        // Someone else is not affected.
        assertThat(limiter.tryAsk("2.2.2.2", "device-bbbb").allowed()).isTrue();
    }

    @Test
    void sameIpWithANewBrowserIdIsStillLimited() {
        DemoLimiter limiter = limiter(2, 100);
        limiter.tryAsk("1.1.1.1", "device-aaaa");
        limiter.tryAsk("1.1.1.1", "device-bbbb");
        assertThat(limiter.tryAsk("1.1.1.1", "device-cccc").allowed()).isFalse();
    }

    @Test
    void sameBrowserFromANewIpIsStillLimited() {
        DemoLimiter limiter = limiter(2, 100);
        limiter.tryAsk("1.1.1.1", "device-aaaa");
        limiter.tryAsk("2.2.2.2", "device-aaaa");
        assertThat(limiter.tryAsk("3.3.3.3", "device-aaaa").allowed()).isFalse();
    }

    @Test
    void withoutABrowserIdTheIpStillCounts() {
        DemoLimiter limiter = limiter(1, 100);
        assertThat(limiter.tryAsk("1.1.1.1", null).allowed()).isTrue();
        assertThat(limiter.tryAsk("1.1.1.1", null).allowed()).isFalse();
    }

    @Test
    void dailyTotalCapsEveryoneTogether() {
        DemoLimiter limiter = limiter(10, 2);
        limiter.tryAsk("1.1.1.1", null);
        limiter.tryAsk("2.2.2.2", null);
        DemoLimiter.Decision third = limiter.tryAsk("3.3.3.3", null);
        assertThat(third.allowed()).isFalse();
        assertThat(third.message()).contains("all of today's questions");
    }

    @Test
    void questionsComeBackAfter24Hours() {
        DemoLimiter limiter = limiter(1, 1);
        limiter.tryAsk("1.1.1.1", "device-aaaa");
        assertThat(limiter.tryAsk("1.1.1.1", "device-aaaa").allowed()).isFalse();

        clock.now = clock.now.plus(Duration.ofHours(24));
        assertThat(limiter.remaining("1.1.1.1", "device-aaaa")).isEqualTo(1);
        assertThat(limiter.tryAsk("1.1.1.1", "device-aaaa").allowed()).isTrue();
    }

    @Test
    void remainingDoesNotUseAQuestion() {
        DemoLimiter limiter = limiter(5, 100);
        assertThat(limiter.remaining("1.1.1.1", "device-aaaa")).isEqualTo(5);
        assertThat(limiter.remaining("1.1.1.1", "device-aaaa")).isEqualTo(5);
    }
}
