// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.internal.JdbcAssetService;
import org.kitchensink.erp.assets.web.AssetsController;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition of the Assets register, service and server-rendered screens. */
@Configuration(proxyBeanMethods = false)
@Import(AssetsController.class)
public class AssetsConfiguration {
    /** Creates Assets composition. */
    public AssetsConfiguration() {}

    /**
     * Supplies a UTC clock for date validation and audit timestamps.
     * @return UTC clock
     */
    @Bean
    @Qualifier("assetsClock")
    public Clock assetsClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates the entity-scoped asset service.
     * @param jdbc transaction-aware JDBC template
     * @param platform public Platform collaborator
     * @param catalog public Catalog SKU API
     * @param accounting public cost-center API; no journal is written in this slice
     * @param clock deterministic Assets clock
     * @return configured public service
     */
    @Bean
    public AssetService assetService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                     AccountingService accounting, @Qualifier("assetsClock") Clock clock) {
        return new JdbcAssetService(jdbc, platform, catalog, accounting, clock);
    }

    /**
     * Registers Fixed Assets pages and rendered review routes in the shared application navigation.
     * @return the Fixed Assets navigation contributor
     */
    @Bean
    public ModuleNavigationContributor assetsNavigationContributor() {
        return () -> List.of(new NavigationEntry("assets", "assets", NavigationGroup.FINANCE, 6,
                "Fixed Assets", "/assets", "entity", List.of("/assets", "/assets/{assetId}/transfers",
                        "/assets/{assetId}/disposals"), Actor.Role.VIEWER,
                NavigationAvailability.AVAILABLE));
    }
}