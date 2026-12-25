// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.ProductionIssueEvidence;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceProvider;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketTransitionGuard;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJobService;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.kitchensink.erp.workflow.api.CheckoutWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowFinishedOutputService;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
import org.kitchensink.erp.workflow.api.SupplierReturnPostingWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionGenealogyService;
import org.kitchensink.erp.workflow.api.ProductionCompletionWorkflowService;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;
import org.kitchensink.erp.workflow.api.ProjectCostImportWorkflowService;
import org.kitchensink.erp.workflow.api.ServiceAppointmentWorkflowService;
import org.kitchensink.erp.workflow.api.ServiceBillingWorkflowService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJobService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowService;
import org.kitchensink.erp.workflow.api.WorkforcePostingWorkflowService;
import org.kitchensink.erp.workflow.api.WipMaterialReturnWorkflowService;
import org.kitchensink.erp.workflow.internal.FixedAssetDepreciationJobServiceImpl;
import org.kitchensink.erp.workflow.internal.FixedAssetPostingWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.CheckoutWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.JdbcWorkflowFinishedOutputService;
import org.kitchensink.erp.workflow.internal.JdbcOutputReportWorkflowService;
import org.kitchensink.erp.workflow.internal.JdbcProductionWipAccountingPostingService;
import org.kitchensink.erp.workflow.internal.WipMaterialReturnWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.CustomerReturnPostingWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.SupplierReturnPostingWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.InventoryProductionIssueEvidence;
import org.kitchensink.erp.workflow.internal.JdbcInventoryWipSourceVerifier;
import org.kitchensink.erp.workflow.internal.JdbcShipmentPostingWorkflowService;
import org.kitchensink.erp.workflow.internal.ProductionRunWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.JdbcProductionGenealogyService;
import org.kitchensink.erp.workflow.internal.JdbcProductionCompletionWorkflowService;
import org.kitchensink.erp.workflow.internal.WorkflowRecallEvidenceProviderImpl;
import org.kitchensink.erp.workflow.internal.JdbcPurchaseReceiptPostingWorkflowService;
import org.kitchensink.erp.workflow.internal.ProjectCostImportWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.ServiceAppointmentTransitionGuard;
import org.kitchensink.erp.workflow.internal.ServiceAppointmentWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.ServiceBillingWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.SubscriptionBillingJobServiceImpl;
import org.kitchensink.erp.workflow.internal.SubscriptionBillingWorkflowServiceImpl;
import org.kitchensink.erp.workflow.internal.WorkflowServiceImpl;
import org.kitchensink.erp.workflow.web.WorkflowJobsController;
import org.kitchensink.erp.workflow.internal.WorkforcePostingWorkflowServiceImpl;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Explicit Workflow composition using public contracts of adjacent modules. */
@AutoConfiguration
@Import(WorkflowJobsController.class)
public class WorkflowConfiguration {
    /** Creates the Workflow configuration. */
    public WorkflowConfiguration() {}

    /** Registers the durable Workflow job screens in Management navigation.
     * @return the Workflow job navigation entry and exact rendered-page patterns
     */
    @Bean
    public ModuleNavigationContributor workflowJobsNavigationContributor() {
        return () -> List.of(new NavigationEntry("workflow-jobs", "workflow", NavigationGroup.MANAGEMENT, 1,
                "Workflow jobs", "/workflow/jobs", "operations",
                List.of("/workflow/jobs", "/workflow/jobs/{family}", "/workflow/jobs/{family}/{jobId}"),
                Actor.Role.ADMIN, NavigationAvailability.AVAILABLE));
    }

    /** Creates atomic Storefront checkout consumption and end-to-end sales settlement.
     * @param jdbc transaction-aware access to Workflow-owned consumption state
     * @param platform entity authorization, functional currency and audit trail
     * @param storefront owner of complete immutable checkout source snapshots
     * @param sales owner of Sales order snapshots and Inventory reservations
     * @param fulfillment owner of pick, pack and shipment records
     * @param shipmentPosting atomic shipment confirmation and COGS posting owner
     * @param returnPosting owner of the inspected return disposition and stock-cost reversal
     * @param receivables owner of Sales invoices, payments, credits and allocations
     * @return public approved-checkout consumption, settlement and return/refund commands
     */
    @Bean
    @ConditionalOnBean({StorefrontService.class, SalesService.class, FulfillmentService.class,
            ReceivablesService.class})
    public CheckoutWorkflowService checkoutWorkflowService(JdbcTemplate jdbc, PlatformService platform,
            StorefrontService storefront, SalesService sales, FulfillmentService fulfillment,
            ShipmentPostingWorkflowService shipmentPosting, CustomerReturnPostingWorkflowService returnPosting,
            ReceivablesService receivables) {
        return new CheckoutWorkflowServiceImpl(jdbc, platform, storefront, sales, fulfillment, shipmentPosting,
                returnPosting, receivables, Clock.systemUTC());
    }

    /** Creates shipment posting orchestration on the shared transaction-aware JDBC connection.
     * @param jdbc transaction-aware JDBC access
     * @param platform entity ownership and functional-currency reads
     * @param fulfillment owner of physical shipment confirmation and stock effects
     * @param accounting owner of journal posting and role-based accounts
     * @return public shipment posting operations
     */
    @Bean
    public ShipmentPostingWorkflowService shipmentPostingWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, FulfillmentService fulfillment,
            AccountingService accounting) {
        return new JdbcShipmentPostingWorkflowService(jdbc, platform, fulfillment, accounting);
    }

    /** Creates the atomic inspected customer-return disposition and posted COGS-reversal workflow.
     * @param jdbc transaction-aware access to Workflow-owned return evidence
     * @param platform entity authority, functional currency, periods and audit trail
     * @param sales approved return and order-line source owner
     * @param fulfillment inspected disposition and original shipment-effect owner
     * @param shipmentPosting existing immutable shipment COGS posting outcomes
     * @param accounting source-journal guards, mapped roles and return-journal owner
     * @param clock controlled source of the immutable Workflow recording instant
     * @return public atomic customer-return posting operations
     */
    @Bean
    @ConditionalOnBean({SalesService.class, CatalogService.class, FulfillmentService.class,
            ShipmentPostingWorkflowService.class})
    public CustomerReturnPostingWorkflowService customerReturnPostingWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, SalesService sales, CatalogService catalog,
            FulfillmentService fulfillment,
            ShipmentPostingWorkflowService shipmentPosting,
            AccountingService accounting, @Qualifier("subscriptionClock") Clock clock) {
        return new CustomerReturnPostingWorkflowServiceImpl(jdbc, platform, sales, catalog, fulfillment,
                shipmentPosting, accounting, clock);
    }

    /** Creates the atomic supplier-return, Inventory value and Payables credit workflow.
     * @param jdbc transaction-aware access to Workflow-owned return mappings
     * @param platform entity serialization, period guard and audit trail
     * @param procurement owner of immutable supplier-return and receipt evidence
     * @param inventory owner of original-layer supplier-return issues
     * @param catalog source unit and tracking-policy owner
     * @param payables owner of posted PO invoice and return-linked credit
     * @param accounting source-journal guards, mapped roles and posting
     * @param clock controlled source of the immutable result-recorded instant
     * @return public atomic supplier-return posting operations
     */
    @Bean
    @ConditionalOnBean({ProcurementService.class, InventoryService.class, CatalogService.class,
            PayablesService.class, AccountingService.class})
    public SupplierReturnPostingWorkflowService supplierReturnPostingWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, ProcurementService procurement,
            InventoryService inventory, CatalogService catalog, PayablesService payables,
            AccountingService accounting, @Qualifier("subscriptionClock") Clock clock) {
        return new SupplierReturnPostingWorkflowServiceImpl(jdbc, platform, procurement, inventory,
                catalog, payables, accounting, clock);
    }

    /** Creates the atomic Procurement receipt to Inventory and receipt-accrual posting.
     * @param jdbc transaction-aware access to Workflow-owned receipt links
     * @param platform entity authorization, functional currency and period guard
     * @param procurement owner of immutable receipt-time source valuation
     * @param catalog source-to-base unit conversion and tracking policy
     * @param inventory owner of physical receipt posting and movement evidence
     * @param accounting owner of journal posting and role-based accounts
     * @return public purchase-receipt posting operations
     */
    @Bean
    @ConditionalOnBean({ProcurementService.class, CatalogService.class, InventoryService.class,
            AccountingService.class})
    public PurchaseReceiptPostingWorkflowService purchaseReceiptPostingWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, ProcurementService procurement,
            CatalogService catalog, InventoryService inventory, AccountingService accounting) {
        return new JdbcPurchaseReceiptPostingWorkflowService(jdbc, platform, procurement, catalog, inventory,
                accounting);
    }

    /** Creates the atomic Service-to-Receivables handoff.
     * @param platform entity authorization and functional currency
     * @param pricing invoice-date tax authority
     * @param receivables invoice creation and posting owner
     * @param service completed-work and invoice-link owner
     * @return public Service billing workflow operations
     */
    @Bean
    public ServiceBillingWorkflowService serviceBillingWorkflowService(
            PlatformService platform, PricingService pricing, ReceivablesService receivables,
            ServiceBillableWorkService service) {
        return new ServiceBillingWorkflowServiceImpl(platform, pricing, receivables, service);
    }

    /** Creates the atomic Subscription-preview-to-Receivables handoff.
     * @param jdbc transaction-aware JDBC access for the Workflow-owned result
     * @param platform entity authorization and functional currency
     * @param pricing invoice-date tax authority
     * @param receivables invoice creation and posting owner
     * @param subscriptions read-only renewal preview source owner
     * @return public Subscription billing workflow operations
     */
    @Bean
    public SubscriptionBillingWorkflowService subscriptionBillingWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, PricingService pricing,
            ReceivablesService receivables, SubscriptionService subscriptions,
            @Qualifier("subscriptionClock") Clock clock) {
        return new SubscriptionBillingWorkflowServiceImpl(jdbc, platform, pricing, receivables, subscriptions, clock);
    }

    /** Creates the durable Subscription billing batch job coordinator.
     * @param jdbc transaction-aware access to Workflow-owned batch state
     * @param platform entity authorization and serialization boundary
     * @param pricing invoice-date tax-rule preview
     * @param subscriptions read-only preview source owner
     * @param billing existing atomic single-preview billing operation
     * @param transactions shared transaction manager for per-preview atomic effects
     * @param clock controlled source for job and item history timestamps
     * @return public batch preview, execution, inspection and recovery operations
     */
    @Bean
    public SubscriptionBillingJobService subscriptionBillingJobService(
            JdbcTemplate jdbc, PlatformService platform, PricingService pricing, SubscriptionService subscriptions,
            SubscriptionBillingWorkflowService billing, PlatformTransactionManager transactions,
            @Qualifier("subscriptionClock") Clock clock) {
        return new SubscriptionBillingJobServiceImpl(jdbc, platform, pricing, subscriptions, billing, transactions, clock);
    }

    /** Creates the atomic Workforce-to-Accounting posting and reversal handoff.
     * @param platform entity ownership and functional currency
     * @param accounting journal construction, posting, mapped roles and reversal owner
     * @param workforce approved source snapshots, posting markers and reimbursement claim consumption
     * @return public payroll and reimbursement posting operations
     */
    @Bean
    public WorkforcePostingWorkflowService workforcePostingWorkflowService(
            PlatformService platform, AccountingService accounting, WorkforceService workforce) {
        return new WorkforcePostingWorkflowServiceImpl(platform, accounting, workforce);
    }

    /** Creates the executable payment-batch coordinator.
     * @param jdbc transaction-aware JDBC access for the entity serialization lock
     * @param platform entity authorization and audit trail
     * @param payables owner of reservations, payments and reversals
     * @param treasury owner of executable batch state and results
     * @return public payment-batch workflow commands
     */
    @Bean
    public WorkflowService workflowService(JdbcTemplate jdbc, PlatformService platform,
                                           PayablesService payables, TreasuryService treasury) {
        return new WorkflowServiceImpl(jdbc, platform, payables, treasury);
    }

    /** Creates the approved Workforce expense-claim to Projects cost-snapshot import.
     * @param jdbc transaction-aware JDBC access for the entity lock and the Workflow-owned import link
     * @param platform entity authorization, functional currency and audit trail
     * @param projects owner of project targets and immutable cost snapshots
     * @param workforce authoritative source of approved expense claims
     * @return public Projects cost-import workflow operations
     */
    @Bean
    public ProjectCostImportWorkflowService projectCostImportWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, ProjectsService projects, WorkforceService workforce) {
        return new ProjectCostImportWorkflowServiceImpl(jdbc, platform, projects, workforce);
    }

    /** Supplies Manufacturing's production-issue evidence port from Inventory's public movement read.
     * @param inventory authoritative owner of issue movements
     * @return stateless evidence port Manufacturing uses to verify issue claims
     */
    @Bean
    public ProductionIssueEvidence productionIssueEvidence(InventoryService inventory) {
        return new InventoryProductionIssueEvidence(inventory);
    }

    /** Creates the Workflow-owned WIP source event store and Inventory verification port.
     * @param jdbc transaction-aware access to immutable Workflow source events
     * @param platform entity authorization for source-event creation
     * @return the verifier Inventory uses to establish and authorize WIP source links
     */
    @Bean
    public JdbcInventoryWipSourceVerifier inventoryWipSourceVerifier(JdbcTemplate jdbc, PlatformService platform) {
        return new JdbcInventoryWipSourceVerifier(jdbc, platform);
    }

    /** Creates the Workflow-owned bridge from immutable production source evidence to Accounting journals.
     * @param jdbc transaction-aware access to posting idempotency records
     * @param platform entity authorization and period checks
     * @param accounting owner of typed account mappings and balanced journals
     * @return the atomic production WIP posting coordinator
     */
    @Bean
    public JdbcProductionWipAccountingPostingService productionWipAccountingPostingService(
            JdbcTemplate jdbc, PlatformService platform, AccountingService accounting) {
        return new JdbcProductionWipAccountingPostingService(jdbc, platform, accounting);
    }

    /** Creates the production component-issue coordinator.
     * @param jdbc transaction-aware JDBC access for the legal-entity lock
     * @param platform entity authorization
     * @param inventory owner of stock and issue movements
     * @param workOrders read access to frozen work-order materials
     * @param production owner of verified production runs
     * @param wipSources Workflow-owned source events and Inventory provenance verifier
     * @param postings Workflow-owned atomic Accounting postings for source movements
     * @return public production-run workflow operations
     */
    @Bean
    public ProductionRunWorkflowService productionRunWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, InventoryService inventory, WorkOrderService workOrders,
            WorkOrderProductionService production, JdbcInventoryWipSourceVerifier wipSources,
            JdbcProductionWipAccountingPostingService postings) {
        return new ProductionRunWorkflowServiceImpl(jdbc, platform, inventory, workOrders, production, wipSources,
                postings);
    }

    /** Creates the durable forward production-genealogy read over public Manufacturing and Inventory evidence.
     * @param jdbc transaction-aware access to Workflow-owned output and snapshot records
     * @param platform entity authorization
     * @param catalog owner of SKU tracking policy
     * @param inventory owner of physical movements and as-of trace snapshots
     * @param production owner of immutable runs and output reports
     * @param workOrders owner of current work-order state
     * @param clock controlled Manufacturing source clock
     * @return bounded public production genealogy query
     */
    @Bean
    public ProductionGenealogyService productionGenealogyService(
            JdbcTemplate jdbc, PlatformService platform, CatalogService catalog, InventoryService inventory,
            WorkOrderProductionService production, WorkOrderService workOrders,
            @Qualifier("manufacturingClock") Clock clock) {
        return new JdbcProductionGenealogyService(jdbc, platform, catalog, inventory, production, workOrders, clock);
    }

    /** Installs Workflow's public-owner evidence adapter for persisted Quality recall reports.
     * @param genealogy actual Workflow production movement links
     * @param inventory owner of exact-identity movement snapshots
     * @param fulfillment owner of delivered shipment proof
     * @param clock controlled capture-observation time for source APIs without a capture timestamp
     * @return the Quality-owned evidence port implementation
     */
    @Bean
    public QualityRecallEvidenceProvider qualityRecallEvidenceProvider(ProductionGenealogyService genealogy,
            InventoryService inventory, FulfillmentService fulfillment,
            @Qualifier("manufacturingClock") Clock clock) {
        return new WorkflowRecallEvidenceProviderImpl(genealogy, inventory, fulfillment, clock);
    }

    /** Creates the atomic accepted-Manufacturing-output to Inventory receipt coordinator.
     * @param jdbc transaction-aware access to Workflow-owned source-to-result links
     * @param platform entity authorization, functional currency and audit trail
     * @param production owner of immutable accepted output reports
     * @param catalog owner of active SKU, tracking and unit-conversion evidence
     * @param inventory owner of physical receipts and movements
     * @return public accepted-output posting operation
     */
    @Bean
    public WorkflowFinishedOutputService workflowFinishedOutputService(
            JdbcTemplate jdbc, PlatformService platform, WorkOrderProductionService production,
            CatalogService catalog, InventoryService inventory) {
        return new JdbcWorkflowFinishedOutputService(jdbc, platform, production, catalog, inventory);
    }

    /** Creates the atomic Workflow producer for immutable Manufacturing output reports.
     * @param jdbc transaction-aware access to Workflow-owned report links
     * @param platform entity authorization and audit trail
     * @param workOrders read access to the frozen work order
     * @param production owner of output reports and operation-cost evidence
     * @param inventory owner of WIP source dispositions
     * @param wipSources Workflow authorization records for Inventory
     * @param finishedOutputs accepted output receipt coordinator
     * @param postings Workflow-owned atomic Accounting postings for output reports
     * @return public atomic output-report operation
     */
    @Bean
    public OutputReportWorkflowService outputReportWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, WorkOrderService workOrders,
            WorkOrderProductionService production, InventoryService inventory,
            JdbcInventoryWipSourceVerifier wipSources, WorkflowFinishedOutputService finishedOutputs,
            JdbcProductionWipAccountingPostingService postings) {
        return new JdbcOutputReportWorkflowService(jdbc, platform, workOrders, production, inventory,
                wipSources, finishedOutputs, postings);
    }

    /** Creates the atomic Workflow producer for explicit unused-material returns.
     * @param jdbc transaction-aware access to immutable Workflow return events
     * @param platform entity authorization, fiscal-period checks and audit trail
     * @param inventory owner of physical WIP returns and allocated source cost
     * @param wipSources Workflow return events and Inventory authorization port
     * @param postings Workflow owner of the corresponding Accounting WIP journal
     * @return public atomic WIP material-return operation
     */
    @Bean
    public WipMaterialReturnWorkflowService wipMaterialReturnWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, WorkOrderService workOrders, InventoryService inventory,
            JdbcInventoryWipSourceVerifier wipSources, JdbcProductionWipAccountingPostingService postings) {
        return new WipMaterialReturnWorkflowServiceImpl(jdbc, platform, workOrders, inventory, wipSources, postings);
    }

    /** Creates the atomic Workflow owner that reconciles persisted WIP before terminal Manufacturing completion.
     * @param jdbc transaction-aware access to Workflow-owned source, report, return and close records
     * @param platform entity authorization, transaction serialization and audit trail
     * @param workOrders owner of current work-order lifecycle state
     * @param production owner of immutable runs, reports, operation allocations and completion
     * @param inventory owner of physical WIP movement and disposition evidence
     * @param wipSources Workflow source-event reader
     * @return public production completion command
     */
    @Bean
    public ProductionCompletionWorkflowService productionCompletionWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, WorkOrderService workOrders,
            WorkOrderProductionService production, InventoryService inventory,
            JdbcInventoryWipSourceVerifier wipSources) {
        return new JdbcProductionCompletionWorkflowService(jdbc, platform, workOrders, production, inventory,
                wipSources);
    }
  
    /** Creates the Service ticket transition guard over Workflow-owned appointment records. Service resolves it
     * optionally; it reads only Workflow tables and never calls Service, so it adds no bean cycle.
     * @param jdbc transaction-aware JDBC access for the entity lock and relationship records
     * @return the guard consulted by every public Service ticket state change
     */
    @Bean
    public ServiceTicketTransitionGuard serviceAppointmentTransitionGuard(JdbcTemplate jdbc) {
        return new ServiceAppointmentTransitionGuard(jdbc);
    }

    /** Creates the Service ticket to Workforce appointment coordinator.
     * @param jdbc transaction-aware JDBC access for locks and the Workflow-owned relationship
     * @param platform entity authorization and audit trail
     * @param tickets public Service ticket reads and transitions
     * @param workforce public Workforce appointment commands
     * @param guard mandatory Service transition guard, so booking is never exposed without it
     * @return public Service appointment workflow operations
     */
    @Bean
    public ServiceAppointmentWorkflowService serviceAppointmentWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, ServiceTicketService tickets, WorkforceService workforce,
            ServiceTicketTransitionGuard guard) {
        return new ServiceAppointmentWorkflowServiceImpl(jdbc, platform, tickets, workforce, guard,
                Clock.systemUTC());
    }

    /** Creates the fixed-asset posting coordinator for Payables, Assets, and Receivables owner operations.
     * @param jdbc transaction-aware JDBC access for the entity lock and Workflow-owned capacity/posting rows
     * @param platform entity authorization, functional currency and audit trail
     * @param payables owner of the source invoice and its single AP/tax posting
     * @param accounting sole journal writer and owner of account-role mappings
     * @param assets owner of the asset register and its ledger-posting evidence
     * @param receivables owner of positive disposal-proceeds evidence and its journal
     * @return public fixed-asset posting operations
     */
    @Bean
    public FixedAssetPostingWorkflowService fixedAssetPostingWorkflowService(
            JdbcTemplate jdbc, PlatformService platform, PayablesService payables, AccountingService accounting,
            AssetService assets, ReceivablesService receivables) {
        return new FixedAssetPostingWorkflowServiceImpl(jdbc, platform, payables, accounting, assets, receivables,
                Clock.systemUTC());
    }

    /** Supplies the controlled time source for durable Workflow job history.
     * @return UTC system clock
     */
    @Bean("fixedAssetDepreciationJobClock")
    public Clock fixedAssetDepreciationJobClock() {
        return Clock.systemUTC();
    }

    /** Creates the durable fixed-asset depreciation batch coordinator.
     * @param jdbc transaction-aware access to Workflow-owned batch state
     * @param platform entity authorization, audit trail and serialization boundary
     * @param assets read-only source of persisted depreciation previews
     * @param postings existing atomic fixed-asset posting operation
     * @param transactions shared transaction manager for per-preview atomic effects
     * @param clock controlled source for job and item history timestamps
     * @return public batch preview, execution, inspection and recovery operations
     */
    @Bean
    public FixedAssetDepreciationJobService fixedAssetDepreciationJobService(
            JdbcTemplate jdbc, PlatformService platform, AssetService assets,
            FixedAssetPostingWorkflowService postings, PlatformTransactionManager transactions,
            @Qualifier("fixedAssetDepreciationJobClock") Clock clock) {
        return new FixedAssetDepreciationJobServiceImpl(jdbc, platform, assets, postings, transactions, clock);
    }
}
