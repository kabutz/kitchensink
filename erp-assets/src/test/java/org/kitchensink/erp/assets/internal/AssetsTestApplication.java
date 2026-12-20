// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** Test composition using the actual public Platform, Catalog, Accounting and Assets configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CatalogConfiguration.class, AccountingConfiguration.class,
        AssetsConfiguration.class, AssetsTestShellContextAdvice.class})
public class AssetsTestApplication {
    /** Creates the integration-test application configuration. */
    public AssetsTestApplication() {}

    /** Supplies a fixed UTC clock for deterministic effective dates and audit events. */
    @Bean
    @Primary
    @Qualifier("assetsClock")
    public Clock testAssetsClock() {
        return Clock.fixed(Instant.parse("2029-01-31T12:00:00Z"), ZoneOffset.UTC);
    }
}