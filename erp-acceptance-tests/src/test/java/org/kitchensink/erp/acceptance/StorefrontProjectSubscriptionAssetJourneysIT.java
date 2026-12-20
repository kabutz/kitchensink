// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.assets.api.DepreciationPreviewStatus;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectCostSummary;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.storefront.api.StorefrontCheckout;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionContract;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractStatus;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Exercises bounded non-posting journeys through the packaged public module APIs. */
class StorefrontProjectSubscriptionAssetJourneysIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant CLOCK_TIME = Instant.parse("2030-06-15T12:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2030, 6, 15);
    private static final String UNIT = "QA26EA";
    private static final String FAMILY = "QA26FAMILY";
    private static final String CATEGORY = "QA26CATEGORY";
    private static final String SKU = "QA26-STOREFRONT-SKU";
    private static final String CUSTOMER_REFERENCE = "QA26-CUSTOMER";
    private static final String FOREIGN_CUSTOMER_REFERENCE = "QA26-FOREIGN-CUSTOMER";
    private static final String PRICE_BOOK_CODE = "QA26-BOOK";
    private static final String TAX_CATEGORY = "QA26-VAT";
    private static final String CHECKOUT_DECLINED_KEY = "QA26-CHECKOUT-DECLINED";
    private static final String CHECKOUT_APPROVED_KEY = "QA26-CHECKOUT-APPROVED";
    private static final BigDecimal STOCK_QUANTITY = new BigDecimal("3.000000");

    /** Verifies exact retries, entity/role boundaries, non-posting effects and file-backed reload. */
    @Test
    void nonPostingJourneysKeepExactPublicSnapshotsAcrossRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("non-posting-journeys").toAbsolutePath();
        Scenario scenario;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            assertEquals(CLOCK_TIME, context.getBean("storefrontClock", Clock.class).instant());
            assertEquals(CLOCK_TIME, context.getBean("projectsClock", Clock.class).instant());
            assertEquals(CLOCK_TIME, context.getBean("subscriptionClock", Clock.class).instant());
            assertEquals(CLOCK_TIME, context.getBean("assetsClock", Clock.class).instant());
            PlatformService platform = context.getBean(PlatformService.class);
            CrmService crm = context.getBean(CrmService.class);
            CatalogService catalog = context.getBean(CatalogService.class);
            PricingService pricing = context.getBean(PricingService.class);
            InventoryService inventory = context.getBean(InventoryService.class);
            StorefrontService storefront = context.getBean(StorefrontService.class);
            SalesService sales = context.getBean(SalesService.class);
            ProjectsService projects = context.getBean(ProjectsService.class);
            SubscriptionService subscriptions = context.getBean(SubscriptionService.class);
            AssetService assets = context.getBean(AssetService.class);

            long entityId = platform.legalEntities(ADMIN).getFirst().id();
            platform.createLegalEntity(ADMIN, "QA26-OTHER", "Acceptance isolation entity", "EUR");
            long otherEntityId = platform.legalEntities(ADMIN).stream()
                    .filter(entity -> entity.code().equals("QA26-OTHER"))
                    .findFirst().orElseThrow().id();
            platform.setViewerEntityAccess(ADMIN, otherEntityId, false);

            long customerId = crm.createAccount(ADMIN, entityId, CUSTOMER_REFERENCE,
                    "Acceptance customer", AccountType.ORGANIZATION, null, "QA26-CUSTOMER-ID", null);
            long foreignCustomerId = crm.createAccount(ADMIN, otherEntityId, FOREIGN_CUSTOMER_REFERENCE,
                    "Foreign acceptance customer", AccountType.ORGANIZATION, null, "QA26-FOREIGN-ID", null);

            catalog.createFamily(ADMIN, entityId, FAMILY, "Acceptance products");
            catalog.createCategory(ADMIN, entityId, CATEGORY, "Acceptance products", null);
            catalog.createUnit(ADMIN, entityId, UNIT, "Acceptance each", "COUNT", BigDecimal.ONE);
            long skuId = catalog.createProduct(ADMIN, entityId, SKU, "Acceptance test item",
                    FAMILY, CATEGORY, UNIT, TrackingPolicy.BULK, null, null, null, null, null, Map.of());
            catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
            long publicationId = catalog.createPublication(ADMIN, entityId,
                    "QA26-B2C", "Acceptance storefront", CatalogChannel.B2C);
            catalog.includeSku(ADMIN, entityId, publicationId, skuId);
            catalog.changePublicationStatus(ADMIN, entityId, publicationId, PublicationStatus.ACTIVE);

            pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "Acceptance VAT");
            pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY, new BigDecimal("20"), false,
                    TODAY.minusDays(1), TODAY.plusYears(1));
            long priceBookId = pricing.createPriceBook(ADMIN, entityId, PRICE_BOOK_CODE,
                    "Acceptance storefront book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
            pricing.setBookItem(ADMIN, entityId, priceBookId, skuId, new BigDecimal("25.00"), TAX_CATEGORY);
            pricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);
            pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", "EUR",
                    new BigDecimal("2.00"), BigDecimal.ZERO, null, TAX_CATEGORY);

            long warehouseId = inventory.createWarehouse(ADMIN, entityId,
                    "QA26-WAREHOUSE", "Acceptance warehouse", null);
            long binId = inventory.createBin(ADMIN, entityId, warehouseId, "QA26-MAIN", "Acceptance stock");
            long receiptId = inventory.createReceipt(ADMIN, entityId, "QA26-STOCK", binId, TODAY.minusDays(1),
                    "Opening acceptance stock", List.of(new StockItemRequest(skuId, new BigDecimal("3"), UNIT,
                            new BigDecimal("4.00"), null, null, List.of(), "Acceptance stock")));
            inventory.postReceipt(ADMIN, entityId, receiptId);
            var stockBeforeCheckout = inventory.searchStock(ADMIN, entityId, SKU, null, null, 0, 10)
                    .entries().getFirst();
            assertEquals(STOCK_QUANTITY, stockBeforeCheckout.onHand());
            assertEquals(new BigDecimal("0.000000"), stockBeforeCheckout.reserved());

            storefront.setCartQuantity(ADMIN, entityId, skuId, new BigDecimal("2"));
            StorefrontCheckout declined = storefront.simulateCheckout(ADMIN, entityId, CHECKOUT_DECLINED_KEY,
                    customerId, priceBookId, "", "EUR", "DE", TODAY, StorefrontPaymentOutcome.DECLINED);
            assertEquals(StorefrontCheckoutStatus.DECLINED, declined.status());
            assertEquals(new BigDecimal("50.00"), declined.merchandiseNet());
            assertEquals(new BigDecimal("10.00"), declined.merchandiseTax());
            assertEquals(new BigDecimal("2.40"), declined.shippingGross());
            assertEquals(new BigDecimal("62.40"), declined.total());
            assertEquals(new BigDecimal("2.000"), declined.lines().getFirst().quantity());
            assertEquals("Simulated decline. No Sales order, payment or stock reservation was created.",
                    declined.paymentMessage());
            assertEquals(declined, storefront.simulateCheckout(ADMIN, entityId, CHECKOUT_DECLINED_KEY,
                    customerId, priceBookId, "", "EUR", "DE", TODAY, StorefrontPaymentOutcome.DECLINED));
            assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, entityId,
                    CHECKOUT_DECLINED_KEY, customerId, priceBookId, "", "EUR", "DE", TODAY,
                    StorefrontPaymentOutcome.APPROVED));

            assertThrows(SecurityException.class, () -> storefront.simulateCheckout(VIEWER, entityId,
                    "QA26-CHECKOUT-VIEWER", customerId, priceBookId, "", "EUR", "DE", TODAY,
                    StorefrontPaymentOutcome.APPROVED));
            assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, entityId,
                    "QA26-CHECKOUT-FOREIGN", foreignCustomerId, priceBookId, "", "EUR", "DE", TODAY,
                    StorefrontPaymentOutcome.APPROVED));

            StorefrontCheckout approved = storefront.simulateCheckout(ADMIN, entityId, CHECKOUT_APPROVED_KEY,
                    customerId, priceBookId, "", "EUR", "DE", TODAY, StorefrontPaymentOutcome.APPROVED);
            assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, approved.status());
            assertEquals(new BigDecimal("62.40"), approved.total());
            assertEquals("Simulation approved. Workflow must create the paid order and reserve stock; "
                    + "no payment was posted.", approved.paymentMessage());
            assertEquals(approved, storefront.simulateCheckout(ADMIN, entityId, CHECKOUT_APPROVED_KEY,
                    customerId, priceBookId, "", "EUR", "DE", TODAY, StorefrontPaymentOutcome.APPROVED));
            assertEquals(2, storefront.searchCheckouts(ADMIN, entityId, 0, 10).entries().size());
            assertEquals(new BigDecimal("2.000"), storefront.cart(ADMIN, entityId).lines().getFirst().quantity());
            assertTrue(sales.searchOrders(ADMIN, entityId, "QA26-CHECKOUT", null, 0, 10)
                    .entries().isEmpty());
            var stockAfterCheckout = inventory.searchStock(ADMIN, entityId, SKU, null, null, 0, 10)
                    .entries().getFirst();
            assertEquals(stockBeforeCheckout.onHand(), stockAfterCheckout.onHand());
            assertEquals(stockBeforeCheckout.reserved(), stockAfterCheckout.reserved());
            assertEquals(stockBeforeCheckout.available(), stockAfterCheckout.available());
            assertThrows(IllegalArgumentException.class, () -> storefront.product(ADMIN, otherEntityId, skuId));

            LocalDate projectStartsOn = TODAY.minusDays(30);
            LocalDate projectEndsOn = TODAY.plusDays(30);
            long projectId = projects.createProject(ADMIN, entityId, "QA26-PROJECT", "Acceptance installation",
                    customerId, projectStartsOn, projectEndsOn, new BigDecimal("2000.00"), "QA26-PROJECT-CREATE");
            long taskId = projects.addTask(ADMIN, entityId, projectId, "QA26-TASK", "Acceptance task", null,
                    projectStartsOn, projectEndsOn, new BigDecimal("40.00"));
            ProjectCostSnapshot timeSnapshot = projects.recordApprovedTimeSnapshot(ADMIN, entityId, projectId,
                    taskId, ProjectCostSourceKind.TIME_ENTRY, 26001, 1, "QA26-WF-TIMESHEET", "EMP-EDU-26", TODAY,
                    new BigDecimal("5.50"), new BigDecimal("412.50"), "EUR",
                    "QA26-WF-TIME-APPROVAL", "QA26-WF-APPROVER", "QA26-TIME-IMPORT");
            assertEquals(timeSnapshot, projects.recordApprovedTimeSnapshot(ADMIN, entityId, projectId,
                    taskId, ProjectCostSourceKind.TIME_ENTRY, 26001, 1, "QA26-WF-TIMESHEET", "EMP-EDU-26", TODAY,
                    new BigDecimal("5.50"), new BigDecimal("412.50"), "EUR",
                    "QA26-WF-TIME-APPROVAL", "QA26-WF-APPROVER", "QA26-TIME-IMPORT"));
            assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                    entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 26001, 1, "QA26-WF-TIMESHEET", "EMP-EDU-26", TODAY,
                    new BigDecimal("5.50"), new BigDecimal("413.50"), "EUR",
                    "QA26-WF-TIME-APPROVAL", "QA26-WF-APPROVER", "QA26-TIME-IMPORT"));
            assertEquals(new BigDecimal("5.50"), timeSnapshot.quantity());
            assertEquals(new BigDecimal("412.50"), timeSnapshot.amount());
            assertEquals(TODAY, timeSnapshot.serviceDate());
            assertEquals("QA26-WF-TIMESHEET", timeSnapshot.sourceReference());
            ProjectCostSnapshot expenseSnapshot = projects.recordApprovedExpenseSnapshot(ADMIN, entityId,
                    projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 26002, 1, "QA26-WF-EXPENSE", "TRAVEL", TODAY,
                    new BigDecimal("75.25"), "EUR", "QA26-WF-EXPENSE-APPROVAL",
                    "QA26-WF-APPROVER", "QA26-EXPENSE-IMPORT");
            assertEquals(expenseSnapshot, projects.recordApprovedExpenseSnapshot(ADMIN, entityId,
                    projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 26002, 1, "QA26-WF-EXPENSE", "TRAVEL", TODAY,
                    new BigDecimal("75.25"), "EUR", "QA26-WF-EXPENSE-APPROVAL",
                    "QA26-WF-APPROVER", "QA26-EXPENSE-IMPORT"));
            assertEquals(new BigDecimal("75.25"), expenseSnapshot.amount());
            assertEquals(TODAY, expenseSnapshot.serviceDate());
            assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedExpenseSnapshot(ADMIN,
                    entityId, projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 26003, 1, "QA26-WF-EXPENSE-GBP", "TRAVEL", TODAY,
                    new BigDecimal("20.00"), "GBP", "QA26-WF-EXPENSE-GBP-APPROVAL",
                    "QA26-WF-APPROVER", "QA26-EXPENSE-GBP-IMPORT"));
            assertThrows(SecurityException.class,
                    () -> projects.searchCostSnapshots(VIEWER, entityId, projectId, 0, 10));
            assertThrows(SecurityException.class, () -> projects.recordApprovedTimeSnapshot(VIEWER,
                    entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 26004, 1, "QA26-WF-DENIED", "EMP-EDU-26", TODAY,
                    BigDecimal.ONE, BigDecimal.ONE, "EUR", "QA26-WF-DENIED-APPROVAL",
                    "QA26-WF-APPROVER", "QA26-TIME-DENIED"));
            assertThrows(IllegalArgumentException.class, () -> projects.project(ADMIN, otherEntityId, projectId));
            ProjectCostSummary projectSummary = projects.costSummary(ADMIN, entityId, projectId);
            assertEquals(new BigDecimal("2000.00"), projectSummary.budgetAmount());
            assertEquals(new BigDecimal("487.75"), projectSummary.approvedCostAmount());
            assertEquals(new BigDecimal("-1512.25"), projectSummary.budgetVariance());
            assertEquals(new BigDecimal("1512.25"), projectSummary.remainingBudget());
            assertEquals(new BigDecimal("0.00"), projectSummary.acceptedMilestoneAmount());
            assertEquals(new BigDecimal("-487.75"), projectSummary.estimatedMargin());
            assertEquals(2, projectSummary.snapshotCount());

            long planId = subscriptions.createPlan(ADMIN, entityId, "QA26-SUB-PLAN",
                    "Acceptance monthly service", new BigDecimal("31.00"), "EUR",
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
            LocalDate subscriptionStartsOn = TODAY.minusMonths(2).withDayOfMonth(1);
            long contractId = subscriptions.createContract(ADMIN, entityId, "QA26-SUB-CONTRACT",
                    customerId, planId, subscriptionStartsOn);
            assertEquals(2, subscriptions.previewRenewals(ADMIN, entityId, TODAY));
            assertEquals(0, subscriptions.previewRenewals(ADMIN, entityId, TODAY));
            assertThrows(IllegalArgumentException.class,
                    () -> subscriptions.previewRenewals(ADMIN, entityId, TODAY.plusDays(1)));
            assertThrows(SecurityException.class, () -> subscriptions.previewRenewals(VIEWER, entityId, TODAY));
            List<SubscriptionBillingPreview> subscriptionPreviews = subscriptions.searchBillingPreviews(
                            VIEWER, entityId, "QA26-SUB-CONTRACT", 0, 10).entries().stream()
                    .sorted(Comparator.comparing(SubscriptionBillingPreview::periodStart))
                    .toList();
            assertEquals(2, subscriptionPreviews.size());
            assertEquals(List.of(subscriptionStartsOn, subscriptionStartsOn.plusMonths(1)),
                    subscriptionPreviews.stream().map(SubscriptionBillingPreview::periodStart).toList());
            assertTrue(subscriptionPreviews.stream().allMatch(preview ->
                    preview.amount().equals(new BigDecimal("31.00"))
                            && preview.currency().equals("EUR") && preview.status().equals("PREVIEW")));
            assertThrows(SecurityException.class, () -> subscriptions.cancelContract(VIEWER, entityId,
                    contractId, TODAY.plusDays(1), "Unauthorized cancellation"));
            assertThrows(IllegalArgumentException.class,
                    () -> subscriptions.contract(ADMIN, otherEntityId, contractId));
            LocalDate cancellationDate = TODAY.plusDays(1);
            subscriptions.cancelContract(ADMIN, entityId, contractId, cancellationDate, "Acceptance cancellation");
            subscriptions.cancelContract(ADMIN, entityId, contractId, cancellationDate, "Acceptance cancellation");
            assertThrows(IllegalArgumentException.class, () -> subscriptions.cancelContract(ADMIN, entityId,
                    contractId, cancellationDate, "Changed cancellation reason"));
            SubscriptionContract contract = subscriptions.contract(VIEWER, entityId, contractId);
            assertEquals(SubscriptionContractStatus.CANCELLATION_SCHEDULED, contract.status());
            assertEquals(cancellationDate, contract.cancelledOn());

            LocalDate depreciationPeriodStart = TODAY.minusMonths(1).withDayOfMonth(1);
            LocalDate depreciationPeriodEnd = depreciationPeriodStart.with(TemporalAdjusters.lastDayOfMonth());
            long assetId = assets.registerAcquisition(ADMIN, entityId, "QA26-ASSET", skuId, null,
                    "QA26-ACQUISITION-REF", depreciationPeriodStart,
                    new BigDecimal("1200.00"), BigDecimal.ZERO, 12,
                    DepreciationMethod.STRAIGHT_LINE, null, null, "QA26-ASSET-ACQUISITION");
            assertEquals(assetId, assets.registerAcquisition(ADMIN, entityId, "QA26-ASSET", skuId, null,
                    "QA26-ACQUISITION-REF", depreciationPeriodStart,
                    new BigDecimal("1200.00"), BigDecimal.ZERO, 12,
                    DepreciationMethod.STRAIGHT_LINE, null, null, "QA26-ASSET-ACQUISITION"));
            assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                    "QA26-ASSET", skuId, null, "QA26-ACQUISITION-REF", depreciationPeriodStart,
                    new BigDecimal("1300.00"), BigDecimal.ZERO, 12,
                    DepreciationMethod.STRAIGHT_LINE, null, null, "QA26-ASSET-ACQUISITION"));
            assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                    "QA26-FUTURE-ASSET", skuId, null, "QA26-FUTURE-ACQUISITION", TODAY.plusDays(1),
                    new BigDecimal("100.00"), BigDecimal.ZERO, 12,
                    DepreciationMethod.STRAIGHT_LINE, null, null, "QA26-FUTURE-ASSET-KEY"));
            assertThrows(SecurityException.class, () -> assets.registerAcquisition(VIEWER, entityId,
                    "QA26-DENIED-ASSET", skuId, null, "QA26-DENIED-ACQUISITION", depreciationPeriodStart,
                    new BigDecimal("100.00"), BigDecimal.ZERO, 12,
                    DepreciationMethod.STRAIGHT_LINE, null, null, "QA26-DENIED-ASSET-KEY"));
            assertThrows(IllegalArgumentException.class, () -> assets.asset(ADMIN, otherEntityId, assetId));
            assertThrows(SecurityException.class, () -> assets.asset(VIEWER, entityId, assetId));
            assets.activateAsset(ADMIN, entityId, assetId, depreciationPeriodStart,
                    "Acceptance operational activation");
            Asset asset = assets.asset(ADMIN, entityId, assetId);
            assertEquals(AssetStatus.IN_SERVICE, asset.status());
            assertEquals(AssetLedgerStatus.NOT_POSTED, asset.ledgerStatus());
            DepreciationPreview depreciationPreview = assets.previewDepreciation(ADMIN, entityId, assetId,
                    depreciationPeriodStart, depreciationPeriodEnd, "QA26-ASSET-DEPRECIATION");
            assertEquals(DepreciationPreviewStatus.PREVIEW, depreciationPreview.status());
            assertEquals(new BigDecimal("1200.00"), depreciationPreview.openingCarryingValue());
            assertEquals(new BigDecimal("100.00"), depreciationPreview.depreciationAmount());
            assertEquals(new BigDecimal("1100.00"), depreciationPreview.closingCarryingValue());
            assertEquals(depreciationPreview, assets.previewDepreciation(ADMIN, entityId, assetId,
                    depreciationPeriodStart, depreciationPeriodEnd, "QA26-ASSET-DEPRECIATION"));
            assertThrows(IllegalArgumentException.class, () -> assets.previewDepreciation(ADMIN, entityId,
                    assetId, depreciationPeriodStart, depreciationPeriodEnd.minusDays(1),
                    "QA26-ASSET-INVALID-PERIOD"));
            assertThrows(IllegalArgumentException.class,
                    () -> assets.previewDepreciation(ADMIN, otherEntityId, assetId,
                            depreciationPeriodStart, depreciationPeriodEnd, "QA26-ASSET-FOREIGN"));
            assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());

            scenario = new Scenario(entityId, customerId, priceBookId, projectId,
                    contractId, assetId, cancellationDate, depreciationPeriodStart,
                    declined, approved, timeSnapshot, expenseSnapshot, projectSummary, contract,
                    subscriptionPreviews, asset, depreciationPreview);
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            StorefrontService storefront = context.getBean(StorefrontService.class);
            InventoryService inventory = context.getBean(InventoryService.class);
            SalesService sales = context.getBean(SalesService.class);
            ProjectsService projects = context.getBean(ProjectsService.class);
            SubscriptionService subscriptions = context.getBean(SubscriptionService.class);
            AssetService assets = context.getBean(AssetService.class);

            List<StorefrontCheckout> checkouts = storefront.searchCheckouts(ADMIN, scenario.entityId(), 0, 10)
                    .entries();
            assertEquals(2, checkouts.size());
            assertTrue(checkouts.contains(scenario.declinedCheckout()));
            assertTrue(checkouts.contains(scenario.approvedCheckout()));
            assertEquals(scenario.declinedCheckout(), storefront.simulateCheckout(ADMIN, scenario.entityId(),
                    CHECKOUT_DECLINED_KEY, scenario.customerId(), scenario.priceBookId(), "", "EUR", "DE",
                    TODAY, StorefrontPaymentOutcome.DECLINED));
            assertEquals(scenario.approvedCheckout(), storefront.simulateCheckout(ADMIN, scenario.entityId(),
                    CHECKOUT_APPROVED_KEY, scenario.customerId(), scenario.priceBookId(), "", "EUR", "DE",
                    TODAY, StorefrontPaymentOutcome.APPROVED));
            assertEquals(STOCK_QUANTITY, inventory.searchStock(ADMIN, scenario.entityId(), SKU,
                    null, null, 0, 10).entries().getFirst().available());
            assertTrue(sales.searchOrders(ADMIN, scenario.entityId(), SKU, null, 0, 10)
                    .entries().isEmpty());

            List<ProjectCostSnapshot> snapshots = projects.searchCostSnapshots(ADMIN, scenario.entityId(),
                    scenario.projectId(), 0, 10).entries();
            assertEquals(2, snapshots.size());
            assertTrue(snapshots.contains(scenario.timeSnapshot()));
            assertTrue(snapshots.contains(scenario.expenseSnapshot()));
            assertEquals(scenario.projectSummary(), projects.costSummary(ADMIN, scenario.entityId(),
                    scenario.projectId()));
            assertThrows(IllegalArgumentException.class,
                    () -> projects.project(ADMIN, scenario.entityId() + 1, scenario.projectId()));

            assertEquals(scenario.contract(), subscriptions.contract(VIEWER,
                    scenario.entityId(), scenario.contractId()));
            List<SubscriptionBillingPreview> reloadedPreviews = subscriptions.searchBillingPreviews(
                            VIEWER, scenario.entityId(), "QA26-SUB-CONTRACT", 0, 10).entries().stream()
                    .sorted(Comparator.comparing(SubscriptionBillingPreview::periodStart))
                    .toList();
            assertEquals(scenario.subscriptionPreviews(), reloadedPreviews);
            assertEquals(0, subscriptions.previewRenewals(ADMIN, scenario.entityId(), TODAY));
            subscriptions.cancelContract(ADMIN, scenario.entityId(), scenario.contractId(),
                    scenario.cancellationDate(), "Acceptance cancellation");
            assertEquals(scenario.contract(), subscriptions.contract(VIEWER,
                    scenario.entityId(), scenario.contractId()));

            assertEquals(scenario.asset(), assets.asset(ADMIN, scenario.entityId(), scenario.assetId()));
            assertEquals(scenario.depreciationPreview(), assets.previewDepreciation(ADMIN,
                    scenario.entityId(), scenario.assetId(), scenario.depreciationPeriodStart(),
                    scenario.depreciationPeriodStart().with(TemporalAdjusters.lastDayOfMonth()),
                    "QA26-ASSET-DEPRECIATION"));
            assertEquals(AssetLedgerStatus.NOT_POSTED,
                    assets.asset(ADMIN, scenario.entityId(), scenario.assetId()).ledgerStatus());
        }
    }

    /** Starts the real named-module application on an isolated file-backed H2 database. */
    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("storefrontClock", Clock.fixed(CLOCK_TIME, ZoneOffset.UTC));
                    beanFactory.registerSingleton("projectsClock", Clock.fixed(CLOCK_TIME, ZoneOffset.UTC));
                    beanFactory.registerSingleton("subscriptionClock", Clock.fixed(CLOCK_TIME, ZoneOffset.UTC));
                    beanFactory.registerSingleton("assetsClock", Clock.fixed(CLOCK_TIME, ZoneOffset.UTC));
                }))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private record Scenario(long entityId, long customerId, long priceBookId,
                            long projectId, long contractId, long assetId,
                            LocalDate cancellationDate,
                            LocalDate depreciationPeriodStart,
                            StorefrontCheckout declinedCheckout, StorefrontCheckout approvedCheckout,
                            ProjectCostSnapshot timeSnapshot, ProjectCostSnapshot expenseSnapshot,
                            ProjectCostSummary projectSummary, SubscriptionContract contract,
                            List<SubscriptionBillingPreview> subscriptionPreviews,
                            Asset asset, DepreciationPreview depreciationPreview) {
        private Scenario {
            subscriptionPreviews = List.copyOf(subscriptionPreviews);
        }
    }
}