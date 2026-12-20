// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.subscriptions.config.SubscriptionConfiguration;
import org.kitchensink.erp.subscriptions.web.SubscriptionTestShellContextAdvice;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Test composition using the actual public module configurations and a controllable clock.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, SubscriptionConfiguration.class,
        SubscriptionTestShellContextAdvice.class})
public class SubscriptionTestApplication {
    /**
     * Creates the integration-test application configuration.
     */
    public SubscriptionTestApplication() {
    }

    /**
     * Supplies a deterministic clock for lifecycle and renewal-boundary checks.
     */
    @Bean
    @Primary
    @Qualifier("subscriptionClock")
    public TestClock testSubscriptionClock() {
        return new TestClock(Instant.parse("2026-05-15T12:00:00Z"));
    }

    /**
     * Mutable UTC test clock used only by subscription service tests.
     */
    public static final class TestClock extends Clock {
        private volatile Instant instant;

        /**
         * Creates a clock at the supplied instant.
         */
        public TestClock(Instant instant) {
            this.instant = instant;
        }

        /**
         * Sets the test date at UTC midnight.
         */
        public void setDate(LocalDate date) {
            instant = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            if (!ZoneOffset.UTC.equals(zone)) {
                throw new IllegalArgumentException("Subscription test clock is fixed to UTC");
            }
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
