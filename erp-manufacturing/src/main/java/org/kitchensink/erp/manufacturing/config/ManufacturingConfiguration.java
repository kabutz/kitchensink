// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.config;

import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.internal.JdbcBomRevisionService;
import org.kitchensink.erp.manufacturing.internal.JdbcRoutingService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition for persisted BOM and routing use cases. */
@Configuration(proxyBeanMethods = false)
public class ManufacturingConfiguration {
    /** Creates manufacturing configuration. */
    public ManufacturingConfiguration() {}

    /**
     * Creates the entity-scoped BOM revision service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit operations
     * @param catalog public SKU and unit contracts
     * @return persisted BOM revision commands and queries
     */
    @Bean
    public BomRevisionService bomRevisionService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog) {
        return new JdbcBomRevisionService(jdbc, platform, catalog);
    }

    /**
     * Creates the entity-scoped routing and work-center service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit operations
     * @param catalog public SKU and unit contracts
     * @return persisted routing commands and scheduling previews
     */
    @Bean
    public RoutingService routingService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog) {
        return new JdbcRoutingService(jdbc, platform, catalog);
    }
}
