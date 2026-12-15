// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.config;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.internal.JdbcDemoDataService;
import org.kitchensink.erp.demodata.web.DemoDataController;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import java.time.Clock;
/** Explicit composition; importing this configuration never loads demo records. */
@Configuration(proxyBeanMethods = false)
@Import(DemoDataController.class)
public class DemoDataConfiguration {
    /** Creates the demo configuration. */
    public DemoDataConfiguration() {}
    /** Wires the public transactional seed service to the existing public business APIs. */
    @Bean
    public DemoDataService demoDataService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager,
            PlatformService platform, CrmService crm,
            CatalogService catalog, PricingService pricing, InventoryService inventory, ProcurementService procurement,
            QuotationService quotations, SalesService sales, ProjectsService projects,
            WorkforceService workforce, Clock clock) {
        return new JdbcDemoDataService(jdbc, transactionManager, platform, crm, catalog, pricing, inventory,
                procurement, quotations, sales, projects, workforce, clock);
    }
}
