// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.config;

import java.time.Clock;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.internal.JdbcInstalledAssetService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition for delivered-shipment asset registration and warranty queries. */
@Configuration(proxyBeanMethods = false)
public class ServiceConfiguration {
    /** Creates Service configuration. */
    public ServiceConfiguration() {}

    /**
     * Supplies a UTC clock for immutable asset registration history.
     * @return UTC timestamp source
     */
    @Bean
    @Qualifier("serviceClock")
    public Clock serviceClock() {
        return Clock.systemUTC();
    }

    /**
     * Creates persisted entity-scoped installed-asset use cases.
     * @param jdbc transaction-aware local persistence
     * @param platform entity access and shared audit
     * @param catalog public SKU tracking policy and snapshot
     * @param crm public customer identity lookup
     * @param sales public order and line snapshots
     * @param fulfillment public delivered shipment and issue genealogy
     * @param inventory public latest serial trace
     * @param clock deterministic UTC timestamp source
     * @return installed asset commands, search and warranty eligibility
     */
    @Bean
    public InstalledAssetService installedAssetService(JdbcTemplate jdbc, PlatformService platform,
                                                       CatalogService catalog, CrmService crm,
                                                       SalesService sales, FulfillmentService fulfillment,
                                                       InventoryService inventory,
                                                       @Qualifier("serviceClock") Clock clock) {
        return new JdbcInstalledAssetService(jdbc, platform, catalog, crm, sales, fulfillment, inventory, clock);
    }
}