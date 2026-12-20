// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.config;

import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.internal.JdbcCatalogService;
import org.kitchensink.erp.catalog.web.CatalogController;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition configuration for catalog commands, queries and screens. */
@Configuration(proxyBeanMethods = false)
@Import(CatalogController.class)
public class CatalogConfiguration {
    /** Creates catalog configuration. */
    public CatalogConfiguration() {}

    /**
     * Creates the entity-scoped catalog service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit operations
     * @return public catalog use-case contract
     */
    @Bean
    public CatalogService catalogService(JdbcTemplate jdbc, PlatformService platform) {
        return new JdbcCatalogService(jdbc, platform);
    }

    /**
     * Registers implemented Catalog page routes in the shared navigation contract.
     * @return complete Catalog navigation metadata
     */
    @Bean
    public ModuleNavigationContributor catalogNavigationContributor() {
        return () -> List.of(new NavigationEntry("catalog", "catalog", NavigationGroup.CUSTOMERS_SALES, 2,
                "Catalog", "/catalog", "catalog", List.of(
                "/catalog/convert",
                "/catalog",
                "/catalog/sku/{id}",
                "/catalog/publications",
                "/catalog/publications/{id}",
                "/catalog/channel",
                "/catalog/compare",
                "/catalog/import"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }
}
