// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.MaintenancePlanService;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.ServiceRmaService;
import org.kitchensink.erp.service.api.ServicePartConsumptionService;
import org.kitchensink.erp.service.api.ServiceSkillMappingService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketTransitionGuard;
import org.kitchensink.erp.service.internal.JdbcInstalledAssetService;
import org.kitchensink.erp.service.internal.JdbcMaintenancePlanService;
import org.kitchensink.erp.service.internal.JdbcServiceBillingEvidenceService;
import org.kitchensink.erp.service.internal.JdbcServicePartConsumptionService;
import org.kitchensink.erp.service.internal.JdbcServiceRmaService;
import org.kitchensink.erp.service.internal.JdbcServiceSkillMappingService;
import org.kitchensink.erp.service.internal.JdbcServiceTicketLoaderService;
import org.kitchensink.erp.service.internal.JdbcServiceTicketService;
import org.kitchensink.erp.service.internal.ServiceBillingEvidenceAsOfOperations;
import org.kitchensink.erp.service.internal.ServiceEntityWriteLock;
import org.kitchensink.erp.service.internal.ServicePartConsumptionAsOfOperations;
import org.kitchensink.erp.service.internal.ServiceTicketAsOfOperations;
import org.kitchensink.erp.service.loader.ServiceTicketLoaderService;
import org.kitchensink.erp.service.web.MaintenancePlanController;
import org.kitchensink.erp.service.web.ServiceController;
import org.kitchensink.erp.service.web.ServiceRmaController;
import org.kitchensink.erp.service.web.ServiceTicketController;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit composition for Service workflows and server-rendered pages. */
@Configuration(proxyBeanMethods = false)
@Import({ServiceController.class, ServiceTicketController.class, MaintenancePlanController.class,
        ServiceRmaController.class})
public class ServiceConfiguration {
    /** Creates Service configuration. */
    public ServiceConfiguration() {}

    /**
     * Registers the implemented Service pages in shared application navigation.
     * @return Service navigation metadata
     */
    @Bean
    public ModuleNavigationContributor serviceNavigationContributor() {
        return () -> List.of(new NavigationEntry("service", "service", NavigationGroup.OPERATIONS, 6,
                "Service", "/service/tickets", "service",
                List.of("/service/tickets", "/service/tickets/{ticketId}", "/service/assets",
                        "/service/assets/{assetId}", "/service/maintenance", "/service/maintenance/{planId}",
                        "/service/rmas", "/service/rmas/{rmaId}"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE));
    }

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
     * Creates the shared same-entity transaction lock for Service-owned writes.
     * @param jdbc transaction-aware local persistence
     * @return Service-owned entity serialization helper
     */
    @Bean
    public ServiceEntityWriteLock serviceEntityWriteLock(JdbcTemplate jdbc) {
        return new ServiceEntityWriteLock(jdbc);
    }

    /**
     * Creates persisted entity-scoped installed-asset use cases.
     * @param jdbc transaction-aware local persistence
     * @param entityWriteLock same-entity Service write serialization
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
    public InstalledAssetService installedAssetService(JdbcTemplate jdbc, ServiceEntityWriteLock entityWriteLock,
                                                       PlatformService platform,
                                                       CatalogService catalog, CrmService crm,
                                                       SalesService sales, FulfillmentService fulfillment,
                                                       InventoryService inventory,
                                                       @Qualifier("serviceClock") Clock clock) {
        return new JdbcInstalledAssetService(jdbc, entityWriteLock, platform, catalog, crm, sales, fulfillment,
                inventory, clock);
    }

    /**
     * Creates persisted entity-scoped preventive-maintenance plans and previews.
     * @param jdbc transaction-aware local persistence
     * @param platform entity access and shared audit
     * @param installedAssets public read contract for registered equipment
     * @param entityWriteLock shared same-entity transaction lock
     * @param clock deterministic UTC timestamp source
     * @return maintenance-plan commands, history and schedule previews
     */
    @Bean
    public MaintenancePlanService maintenancePlanService(JdbcTemplate jdbc, PlatformService platform,
                                                         InstalledAssetService installedAssets,
                                                         ServiceEntityWriteLock entityWriteLock,
                                                         @Qualifier("serviceClock") Clock clock) {
        return new JdbcMaintenancePlanService(jdbc, platform, installedAssets, entityWriteLock, clock);
    }

    /**
     * Creates immutable entity-scoped Service skill classification revisions.
     * @param jdbc transaction-aware Service persistence
     * @param platform entity access and shared audit
     * @param entityWriteLock shared same-entity Service write serialization
     * @return the administrator-only mapping publisher and reader
     */
    @Bean
    public ServiceSkillMappingService serviceSkillMappingService(JdbcTemplate jdbc, PlatformService platform,
                                                                 ServiceEntityWriteLock entityWriteLock) {
        return new JdbcServiceSkillMappingService(jdbc, platform, entityWriteLock);
    }

    /**
     * Creates persisted entity-scoped diagnostic tickets and SLA monitoring.
     * @param jdbc transaction-aware local persistence
     * @param platform entity access and shared audit
     * @param installedAssets public Service asset read contract
     * @param skillMappings public Service classification read contract
     * @param entityWriteLock shared same-entity transaction lock
     * @param clock deterministic UTC timestamp source
     * @param transitionGuards optional guard (for example Workflow appointments) checked before state changes
     * @return ticket commands, search, history and SLA queries
     */
    @Bean
    @Primary
    public ServiceTicketService serviceTicketService(JdbcTemplate jdbc, PlatformService platform,
                                                     InstalledAssetService installedAssets,
                                                     ServiceSkillMappingService skillMappings,
                                                     ServiceEntityWriteLock entityWriteLock,
                                                     @Qualifier("serviceClock") Clock clock,
                                                     ObjectProvider<ServiceTicketTransitionGuard> transitionGuards) {
        return new JdbcServiceTicketService(jdbc, platform, installedAssets, skillMappings, entityWriteLock, clock,
                transitionGuards);
    }

    /** Exposes date-aware ticket commands only to internal Service coordinators.
     * @param tickets public ticket bean, whose implementation also implements the internal contract
     * @return the internal date-aware ticket operations
     */
    @Bean
    public ServiceTicketAsOfOperations serviceTicketAsOfOperations(ServiceTicketService tickets) {
        return (ServiceTicketAsOfOperations) tickets;
    }

    /**
     * Creates persisted RMA records and provisional covered-charge calculations.
     * @param jdbc transaction-aware local persistence
     * @param entityWriteLock shared same-entity Service write lock
     * @param platform entity access and shared audit
     * @param catalog public active SKU and base-unit validation
     * @param tickets public source ticket snapshots
     * @param clock deterministic UTC timestamp source
     * @return RMA commands, search and immutable event history
     */
    @Bean
    public ServiceRmaService serviceRmaService(JdbcTemplate jdbc, ServiceEntityWriteLock entityWriteLock,
                                               PlatformService platform, CatalogService catalog,
                                               ServiceTicketService tickets,
                                               @Qualifier("serviceClock") Clock clock) {
        return new JdbcServiceRmaService(jdbc, entityWriteLock, platform, catalog, tickets, clock);
    }

    /**
     * Creates Service commands that delegate physical stock issues to Inventory.
     * @param jdbc transaction-aware Service link persistence
     * @param entityWriteLock shared same-entity Service write lock
     * @param platform entity access and shared audit
     * @param catalog public active SKU and base-unit validation
     * @param inventory sole owner of physical issue and FIFO cost
     * @param tickets public ticket state and history commands
     * @param ticketAsOfOperations internal dated ticket commands
     * @param clock deterministic UTC timestamp source
     * @return ticket-linked part consumption commands and history queries
     */
    @Bean
    @Primary
    public ServicePartConsumptionService servicePartConsumptionService(JdbcTemplate jdbc,
                                                                       ServiceEntityWriteLock entityWriteLock,
                                                                       PlatformService platform,
                                                                       CatalogService catalog,
                                                                       InventoryService inventory,
                                                                       ServiceTicketService tickets,
                                                                       ServiceTicketAsOfOperations ticketAsOfOperations,
                                                                       @Qualifier("serviceClock") Clock clock) {
        return new JdbcServicePartConsumptionService(jdbc, entityWriteLock, platform, catalog, inventory, tickets,
                ticketAsOfOperations, clock);
    }

    /** Exposes date-aware parts commands only to the Service loader facade.
     * @param parts public parts service bean, whose implementation also implements the internal contract
     * @return the internal date-aware parts operations
     */
    @Bean
    public ServicePartConsumptionAsOfOperations servicePartConsumptionAsOfOperations(
            ServicePartConsumptionService parts) {
        return (ServicePartConsumptionAsOfOperations) parts;
    }

    /** Creates Service-owned customer authorization and immutable completed-work evidence.
     * @param jdbc transaction-aware Service persistence
     * @param entityWriteLock same-entity Service write serialization
     * @param platform entity access, functional currency and shared audit
     * @param crm public customer billing-address snapshots
     * @param catalog public Catalog SKU identity and units
     * @param tickets public ticket snapshots and guarded completion
     * @param parts public Service-to-Inventory issue evidence
     * @param ticketAsOfOperations internal dated ticket commands
     * @param clock deterministic approval/completion time source
     * @param transitionGuards optional guard checked before completion evidence is written
     * @return both Service billing-evidence contracts
     */
    @Bean
    @Primary
    public JdbcServiceBillingEvidenceService serviceBillingEvidenceService(
            JdbcTemplate jdbc, ServiceEntityWriteLock entityWriteLock, PlatformService platform, CrmService crm,
            CatalogService catalog, ServiceTicketService tickets, ServicePartConsumptionService parts,
            ServiceTicketAsOfOperations ticketAsOfOperations, @Qualifier("serviceClock") Clock clock,
            ObjectProvider<ServiceTicketTransitionGuard> transitionGuards) {
        return new JdbcServiceBillingEvidenceService(jdbc, entityWriteLock, platform, crm, catalog, tickets, parts,
                ticketAsOfOperations, clock, transitionGuards);
    }

    /** Exposes date-aware completed-work commands only to the Service loader facade.
     * @param billableWork public completed-work service bean, whose implementation also implements the internal contract
     * @return the internal date-aware completed-work operations
     */
    @Bean
    public ServiceBillingEvidenceAsOfOperations serviceBillingEvidenceAsOfOperations(
            ServiceBillableWorkService billableWork) {
        return (ServiceBillingEvidenceAsOfOperations) billableWork;
    }

    /** Creates restricted, date-aware Service commands for the Demo Data module.
     * @param tickets existing transactional ticket coordinator
     * @param parts existing transactional Inventory issue coordinator
     * @param billingEvidence existing transactional completed-work coordinator
     * @return the Demo Data-only historical ticket loader
     */
    @Bean
    public ServiceTicketLoaderService serviceTicketLoaderService(ServiceTicketAsOfOperations tickets,
                                                                 ServicePartConsumptionAsOfOperations parts,
                                                                 ServiceBillingEvidenceAsOfOperations billingEvidence) {
        return new JdbcServiceTicketLoaderService(tickets, parts, billingEvidence);
    }
}