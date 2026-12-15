// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.config;

import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.internal.JdbcCatalogService;
import org.kitchensink.erp.catalog.web.CatalogController;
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
}
