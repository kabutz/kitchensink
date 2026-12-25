// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.web.ReportingController;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** Internal Spring composition for the reporting query and its read-only routes. */
@AutoConfiguration
@Import(ReportingController.class)
public class ReportingAutoConfiguration {
    /** Creates the read-only reporting service.
     * @param platform entity authorization and metadata
     * @param accounting financial owner queries
     * @param inventory historical on-hand FIFO valuation
     * @param risk inventory owner queries
     * @param projects project owner queries
     * @param workforce entity-wide utilization source and employee detail pages
     * @param manufacturing Manufacturing output-yield source snapshot
     * @param quality Quality-owned aggregate defect and inspection snapshot
     * @param quotations accepted quotation cohort and history reads
     * @param sales accepted quote conversion evidence and order pages
     * @param receivables posted Sales document and Accounting reversal evidence
     * @param fulfillment physical received-return cohort and Sales-line linkage
     * @param serviceTickets Service-owned aggregate SLA source
     * @param procurement current pipeline and receipt-source evidence
     * @param payables posted PO invoice and credit aggregates
     * @param subscriptions effective-dated contract-rate snapshots
     * @param subscriptionBillingWorkflow recorded Subscription invoice and no-charge outcomes
     * @param clock report generation clock
     * @return the public Reporting service contract
     */
    @Bean
    public ReportingService reportingService(PlatformService platform, AccountingService accounting,
            InventoryService inventory,
            RiskService risk, ProjectsService projects, WorkforceService workforce,
            WorkOrderProductionService manufacturing,
            QualityService quality,
            QuotationService quotations, SalesService sales, ReceivablesService receivables,
            FulfillmentService fulfillment,
            ServiceTicketService serviceTickets,
            ProcurementService procurement, PayablesService payables, SubscriptionService subscriptions,
            SubscriptionBillingWorkflowService subscriptionBillingWorkflow,
            @Qualifier("reportingClock") Clock clock) {
        return new ReportingServiceImpl(platform, accounting, inventory, risk, projects, workforce, manufacturing, quality,
                serviceTickets, quotations, sales, receivables, fulfillment, procurement, payables, subscriptions,
                subscriptionBillingWorkflow, clock);
    }

    /** Supplies a UTC clock for quote-report snapshot generation.
     * @return system UTC clock used only for the report's generatedAt value
     */
    @Bean
    @Qualifier("reportingClock")
    @ConditionalOnMissingBean(name = "reportingClock")
    public Clock reportingClock() {
        return Clock.systemUTC();
    }

    /** Registers the implemented Reporting pages in the Management group.
     * @return the live, administrator-visible Reporting entry
     */
    @Bean
    public ModuleNavigationContributor reportingNavigationContributor() {
        return () -> List.of(new NavigationEntry("reporting", "reporting", NavigationGroup.MANAGEMENT,
                2, "Reports", "/reporting/project-margin", "reports",
                List.of("/reporting/project-margin", "/reporting/financial-dashboard",
                        "/reporting/inventory-aging", "/reporting/overdue-balances",
                        "/reporting/manufacturing-yield", "/reporting/procurement-spend",
                        "/reporting/workforce-utilization", "/reporting/service-sla", "/reporting/quote-conversion",
                        "/reporting/quote-conversion/orders", "/reporting/sales-channel-customer-product",
                        "/reporting/recurring-revenue", "/reporting/cash-conversion-cycle",
                        "/reporting/quality-defects", "/reporting/inventory-turns"),
                Actor.Role.ADMIN, NavigationAvailability.AVAILABLE));
    }
}