// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.MrpPlanService;
import org.kitchensink.erp.manufacturing.api.ProductionIssueEvidence;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.internal.JdbcBomRevisionService;
import org.kitchensink.erp.manufacturing.internal.JdbcMrpPlanService;
import org.kitchensink.erp.manufacturing.internal.JdbcRoutingService;
import org.kitchensink.erp.manufacturing.internal.JdbcWorkCenterRateService;
import org.kitchensink.erp.manufacturing.internal.JdbcWorkOrderProductionLoaderService;
import org.kitchensink.erp.manufacturing.internal.JdbcWorkOrderProductionService;
import org.kitchensink.erp.manufacturing.internal.JdbcWorkOrderService;
import org.kitchensink.erp.manufacturing.loader.WorkOrderProductionLoaderService;
import org.kitchensink.erp.manufacturing.web.BomRevisionController;
import org.kitchensink.erp.manufacturing.web.ManufacturingController;
import org.kitchensink.erp.manufacturing.web.SchedulingController;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition for persisted BOM, MRP, routing, work-center rates and production use cases. */
@Configuration(proxyBeanMethods = false)
@Import({ManufacturingController.class, BomRevisionController.class, SchedulingController.class})
public class ManufacturingConfiguration {
    /** Creates manufacturing configuration. */
    public ManufacturingConfiguration() {}

    /**
     * Registers the implemented Manufacturing pages in shared application navigation.
     * @return Manufacturing navigation metadata
     */
    @Bean
    public ModuleNavigationContributor manufacturingNavigationContributor() {
        return () -> List.of(new NavigationEntry("manufacturing", "manufacturing", NavigationGroup.OPERATIONS, 4,
                "Manufacturing", "/manufacturing/work-orders", "manufacturing",
                List.of("/manufacturing/work-orders", "/manufacturing/work-orders/{workOrderId}",
                        "/manufacturing/boms", "/manufacturing/boms/explosion", "/manufacturing/schedule"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }

    /**
     * Supplies a UTC clock for persisted work-order timestamps.
     * @return UTC clock used for work-order timestamps
     */
    @Bean
    @Qualifier("manufacturingClock")
    public Clock manufacturingClock() {
        return Clock.systemUTC();
    }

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

    /**
     * Creates the entity-scoped effective-dated work-center rate service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit operations
     * @param clock deterministic UTC timestamp source
     * @return immutable work-center rate commands and queries
     */
    @Bean
    public WorkCenterRateService workCenterRateService(JdbcTemplate jdbc, PlatformService platform,
                                                       @Qualifier("manufacturingClock") Clock clock) {
        return new JdbcWorkCenterRateService(jdbc, platform, clock);
    }

    /**
     * Creates the entity-scoped draft work-order service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit operations
     * @param catalog public Catalog SKU contract
     * @param bomRevisions public persisted BOM contract
     * @param clock deterministic UTC timestamp source
     * @return persisted draft work-order commands and queries
     */
    @Bean
    public WorkOrderService workOrderService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                             BomRevisionService bomRevisions,
                                             @Qualifier("manufacturingClock") Clock clock) {
        return new JdbcWorkOrderService(jdbc, platform, catalog, bomRevisions, clock);
    }

    /**
     * Creates Manufacturing-owned release, component-issue and operation-confirmation persistence.
     * @param jdbc transaction-aware Manufacturing persistence
     * @param platform entity access and shared audit operations
     * @param workOrders public immutable work-order snapshot service
     * @param rates effective-dated work-center cost rates
     * @param evidence optional Inventory evidence port supplied by a future Workflow adapter
     * @param clock deterministic UTC timestamp source
     * @return release, production-run and cost-confirmation commands and queries
     */
    @Bean
    public WorkOrderProductionService workOrderProductionService(JdbcTemplate jdbc, PlatformService platform,
                                                                 CatalogService catalog,
                                                                 WorkOrderService workOrders,
                                                                 WorkCenterRateService rates,
                                                                 ObjectProvider<ProductionIssueEvidence> evidence,
                                                                 @Qualifier("manufacturingClock") Clock clock) {
        return new JdbcWorkOrderProductionService(jdbc, platform, catalog, workOrders, rates, evidence, clock);
    }

    /**
     * Creates restricted historical work-order release commands for the Demo Data module only.
     * @param jdbc transaction-aware Manufacturing persistence
     * @param platform entity access and shared audit operations
     * @param catalog public Catalog contract
     * @param workOrders public immutable work-order snapshot service
     * @param rates effective-dated work-center cost rates
     * @param evidence optional Inventory evidence port used by the shared release implementation
     * @param clock deterministic UTC timestamp source
     * @return the Demo-Data-qualified historical release operation
     */
    @Bean
    public WorkOrderProductionLoaderService workOrderProductionLoaderService(
            JdbcTemplate jdbc, PlatformService platform, CatalogService catalog, WorkOrderService workOrders,
            WorkCenterRateService rates, ObjectProvider<ProductionIssueEvidence> evidence,
            @Qualifier("manufacturingClock") Clock clock) {
        JdbcWorkOrderProductionService production = new JdbcWorkOrderProductionService(jdbc, platform, catalog,
                workOrders, rates, evidence, clock);
        return new JdbcWorkOrderProductionLoaderService(production);
    }

    /**
     * Creates the entity-scoped service for persisting caller-supplied MRP plans and draft suggestions.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit operations
     * @param catalog public SKU and unit contracts
     * @param clock deterministic UTC timestamp source
     * @return persisted MRP plan runs with non-posting suggestions
     */
    @Bean
    public MrpPlanService mrpPlanService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                         @Qualifier("manufacturingClock") Clock clock) {
        return new JdbcMrpPlanService(jdbc, platform, catalog, clock);
    }
}
