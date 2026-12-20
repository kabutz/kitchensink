// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.FinancialSourceDrilldown;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetImpairmentPreview;
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerReconciliation;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.assets.api.DepreciationPreviewStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.workflow.api.FixedAssetChargeResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Verifies posted fixed-asset charges against inclusive register and ledger cutoffs after restart. */
class QaPostedAssetCutoffIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant CLOCK_TIME = Instant.parse("2030-06-15T12:00:00Z");
    private static final LocalDate CAPITALIZATION_DATE = LocalDate.of(2030, 1, 1);
    private static final LocalDate BEFORE_DEPRECIATION = LocalDate.of(2030, 1, 30);
    private static final LocalDate DEPRECIATION_DATE = LocalDate.of(2030, 1, 31);
    private static final LocalDate IMPAIRMENT_DATE = LocalDate.of(2030, 2, 1);
    private static final BigDecimal ASSET_COST = new BigDecimal("2000.00");
    private static final BigDecimal VAT_RATE = new BigDecimal("20.00");
    private static final BigDecimal IMPAIRMENT_AMOUNT = new BigDecimal("100.00");
    private static final String TAX_CATEGORY = "QA250-VAT";
    private static final String INVOICE_REFERENCE = "QA250-AP-INVOICE";
    private static final String INVOICE_SOURCE_KEY = "QA250-AP-SOURCE";
    private static final String SUPPLIER_REFERENCE = "QA250-SUPPLIER";
    private static final String ASSET_REFERENCE = "QA250-ASSET";
    private static final String FAMILY = "QA250-FAMILY";
    private static final String CATEGORY = "QA250-CATEGORY";
    private static final String SKU = "QA250-ASSET-SKU";
    private static final String UNIT = "QA250-EA";

    /** Reconciles real AP capitalization and approved charges before and after each inclusive cutoff. */
    @Test
    void reconcilesWorkflowPostedAssetChargesAndReplaysAfterFileDatabaseRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-posted-asset-cutoffs").toAbsolutePath().normalize();
        Scenario scenario;
        AssetLedgerReconciliation beforeDepreciation;
        List<TrialBalanceRow> trialBalanceBeforeDepreciation;
        List<TrialBalanceRow> trialBalanceAfterImpairment;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            scenario = createAndPostScenario(context);
            AssetService assets = context.getBean(AssetService.class);
            AccountingService accounting = context.getBean(AccountingService.class);

            beforeDepreciation = assertCutoff(context, scenario.entityId(), BEFORE_DEPRECIATION,
                    BigDecimal.ZERO, BigDecimal.ZERO);
            trialBalanceBeforeDepreciation = accounting.trialBalance(ADMIN, scenario.entityId(),
                    BEFORE_DEPRECIATION);
            AssetLedgerReconciliation afterDepreciation = assertCutoff(context, scenario.entityId(),
                    DEPRECIATION_DATE, expectedDepreciation(), BigDecimal.ZERO);
            AssetLedgerReconciliation beforeImpairment = assertCutoff(context, scenario.entityId(),
                    DEPRECIATION_DATE, expectedDepreciation(), BigDecimal.ZERO);
            assertEquals(afterDepreciation, beforeImpairment);
            assertCutoff(context, scenario.entityId(), IMPAIRMENT_DATE,
                    expectedDepreciation(), IMPAIRMENT_AMOUNT);
            trialBalanceAfterImpairment = accounting.trialBalance(ADMIN, scenario.entityId(), IMPAIRMENT_DATE);

            assertEquals(3, assets.ledgerPostings(ADMIN, scenario.entityId(), scenario.assetId()).size());
            assertEquals(List.of(scenario.capitalization().assetEvidenceId(),
                            scenario.depreciation().assetEvidenceId(), scenario.impairment().assetEvidenceId()),
                    assets.ledgerPostings(ADMIN, scenario.entityId(), scenario.assetId()).stream()
                            .map(AssetLedgerPosting::id).toList());
            assertThrows(SecurityException.class, () -> assets.ledgerReconciliation(VIEWER,
                    scenario.entityId(), IMPAIRMENT_DATE));
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            AssetService assets = context.getBean(AssetService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            PayablesService payables = context.getBean(PayablesService.class);
            FixedAssetPostingWorkflowService workflow = context.getBean(FixedAssetPostingWorkflowService.class);

            assertEquals(scenario.capitalization(), workflow.posting(ADMIN,
                    scenario.entityId(), scenario.capitalization().id()));
            assertEquals(scenario.capitalization(), workflow.capitalizeApExpenseLine(ADMIN, scenario.entityId(),
                    scenario.assetId(), scenario.invoiceId(), 1, ASSET_COST, CAPITALIZATION_DATE, null));
            assertEquals(scenario.depreciation(), workflow.charge(ADMIN,
                    scenario.entityId(), scenario.depreciation().id()));
            assertEquals(scenario.depreciation(), workflow.postDepreciation(ADMIN, scenario.entityId(),
                    scenario.assetId(), scenario.depreciationPreviewId()));
            assertEquals(scenario.impairment(), workflow.charge(ADMIN,
                    scenario.entityId(), scenario.impairment().id()));
            assertEquals(scenario.impairment(), workflow.postImpairment(ADMIN, scenario.entityId(),
                    scenario.assetId(), scenario.impairmentPreviewId()));

            PayableInvoice reloadedInvoice = payables.invoice(ADMIN, scenario.entityId(), scenario.invoiceId());
            assertEquals(scenario.invoice(), reloadedInvoice);
            assertEquals(1, payables.searchInvoices(ADMIN, scenario.entityId(), INVOICE_REFERENCE,
                    PayableInvoiceStatus.POSTED, 0, 10).entries().size());
            assertEquals(scenario.evidence(), assets.ledgerPostings(ADMIN,
                    scenario.entityId(), scenario.assetId()));
            assertEquals(beforeDepreciation, assets.ledgerReconciliation(ADMIN,
                    scenario.entityId(), BEFORE_DEPRECIATION));
            assertEquals(trialBalanceBeforeDepreciation, accounting.trialBalance(ADMIN,
                    scenario.entityId(), BEFORE_DEPRECIATION));
            assertEquals(trialBalanceAfterImpairment, accounting.trialBalance(ADMIN,
                    scenario.entityId(), IMPAIRMENT_DATE));

            assertPostedJournals(context, scenario);
            assertCutoff(context, scenario.entityId(), IMPAIRMENT_DATE,
                    expectedDepreciation(), IMPAIRMENT_AMOUNT);
            assertThrows(SecurityException.class, () -> assets.ledgerReconciliation(VIEWER,
                    scenario.entityId(), IMPAIRMENT_DATE));
        }
    }

    private static Scenario createAndPostScenario(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        CrmService crm = context.getBean(CrmService.class);
        PricingService pricing = context.getBean(PricingService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        PayablesService payables = context.getBean(PayablesService.class);
        AssetService assets = context.getBean(AssetService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        FixedAssetPostingWorkflowService workflow = context.getBean(FixedAssetPostingWorkflowService.class);

        long entityId = platform.legalEntities(ADMIN).getFirst().id();
        if (platform.fiscalPeriodOn(ADMIN, entityId, CAPITALIZATION_DATE).isEmpty()) {
            platform.createFiscalPeriod(ADMIN, entityId, "QA250-FY2030",
                    LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        }
        assertTrue(platform.fiscalPeriodOn(ADMIN, entityId, IMPAIRMENT_DATE).isPresent());

        ensureAccountMapping(accounting, entityId, AccountRole.ACCOUNTS_PAYABLE, AccountType.LIABILITY);
        ensureAccountMapping(accounting, entityId, AccountRole.INPUT_VAT, AccountType.ASSET);
        ensureAccountMapping(accounting, entityId, AccountRole.EXPENSE, AccountType.EXPENSE);
        ensureAccountMapping(accounting, entityId, AccountRole.FIXED_ASSET_COST, AccountType.ASSET);
        ensureAccountMapping(accounting, entityId, AccountRole.ACCUMULATED_DEPRECIATION, AccountType.ASSET);
        ensureAccountMapping(accounting, entityId, AccountRole.DEPRECIATION_EXPENSE, AccountType.EXPENSE);
        ensureAccountMapping(accounting, entityId, AccountRole.ACCUMULATED_IMPAIRMENT, AccountType.ASSET);
        ensureAccountMapping(accounting, entityId, AccountRole.IMPAIRMENT_LOSS, AccountType.EXPENSE);

        long supplierId = crm.createAccount(ADMIN, entityId, SUPPLIER_REFERENCE,
                "QA asset charge supplier", org.kitchensink.erp.crm.api.AccountType.ORGANIZATION,
                null, null, "QA250-VENDOR");
        pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "QA asset charge VAT");
        pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY, VAT_RATE, false,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        payables.configure(ADMIN, entityId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        long invoiceId = payables.createExpenseInvoice(ADMIN, entityId, INVOICE_REFERENCE, INVOICE_SOURCE_KEY,
                supplierId, CAPITALIZATION_DATE, "QA250-SUPPLIER-INVOICE", "EUR", "QA asset acquisition",
                List.of(new ExpenseLineRequest("Fictional workshop press", ASSET_COST, TAX_CATEGORY)));
        payables.submitForApproval(ADMIN, entityId, invoiceId, null);
        payables.approve(ADMIN, entityId, invoiceId, "Approve fixed-asset source invoice");
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(ADMIN, entityId, invoiceId).status());

        catalog.createFamily(ADMIN, entityId, FAMILY, "QA asset family");
        catalog.createCategory(ADMIN, entityId, CATEGORY, "QA asset category", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "QA each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, SKU, "Fictional workshop press", FAMILY, CATEGORY,
                UNIT, TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        long assetId = assets.registerAcquisition(ADMIN, entityId, ASSET_REFERENCE, skuId, null,
                INVOICE_REFERENCE, CAPITALIZATION_DATE, ASSET_COST, BigDecimal.ZERO, 60,
                DepreciationMethod.DECLINING_BALANCE, new BigDecimal("24.00"), null,
                "QA250-ASSET-ACQUISITION");
        Asset asset = assets.activateAsset(ADMIN, entityId, assetId, CAPITALIZATION_DATE,
                "In service for the asset cutoff acceptance test");
        assertEquals(AssetStatus.IN_SERVICE, asset.status());

        FixedAssetPostingResult capitalization = workflow.capitalizeApExpenseLine(ADMIN, entityId,
                assetId, invoiceId, 1, ASSET_COST, CAPITALIZATION_DATE, null);
        PayableInvoice invoice = payables.invoice(ADMIN, entityId, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, invoice.status());
        assertEquals(capitalization.apJournalId(), invoice.journalId());
        assertTrue(capitalization.apPostedByWorkflow());
        assertMoney("2000.00", invoice.netAmount());
        assertMoney("400.00", invoice.taxAmount());
        assertMoney("2400.00", invoice.grossAmount());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());

        DepreciationPreview depreciationPreview = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2030, 1, 1), DEPRECIATION_DATE, "QA250-JAN-DEPRECIATION");
        assertEquals(DepreciationPreviewStatus.PREVIEW, depreciationPreview.status());
        assertMoney("40.00", expectedDepreciation());
        assertMoney("40.00", depreciationPreview.depreciationAmount());
        depreciationPreview = assets.approveDepreciationPreview(ADMIN, entityId, depreciationPreview.id());
        FixedAssetChargeResult depreciation = workflow.postDepreciation(ADMIN, entityId,
                assetId, depreciationPreview.id());

        AssetImpairmentPreview impairmentPreview = assets.recordImpairment(ADMIN, entityId, assetId,
                IMPAIRMENT_DATE, IMPAIRMENT_AMOUNT, "QA250-IMPAIRMENT", "Fictional equipment damage",
                "QA250-IMPAIRMENT-PREVIEW");
        assertMoney("1860.00", impairmentPreview.carryingValueAfter());
        impairmentPreview = assets.approveImpairmentPreview(ADMIN, entityId, impairmentPreview.id());
        FixedAssetChargeResult impairment = workflow.postImpairment(ADMIN, entityId,
                assetId, impairmentPreview.id());

        List<AssetLedgerPosting> evidence = assets.ledgerPostings(ADMIN, entityId, assetId);
        assertEquals(3, evidence.size());
        assertEquals(AssetLedgerPostingEventType.CAPITALIZATION, evidence.getFirst().eventType());
        assertEquals(capitalization.id(), evidence.getFirst().workflowPostingId());
        assertEquals(capitalization.reclassJournalId(), evidence.getFirst().journalId());
        assertEquals(AssetLedgerPostingEventType.DEPRECIATION, evidence.get(1).eventType());
        assertEquals(depreciation.id(), evidence.get(1).workflowPostingId());
        assertEquals(AssetLedgerPostingEventType.IMPAIRMENT, evidence.get(2).eventType());
        assertEquals(impairment.id(), evidence.get(2).workflowPostingId());

        Scenario scenario = new Scenario(entityId, invoiceId, assetId, depreciationPreview.id(),
                impairmentPreview.id(), invoice, capitalization, depreciation, impairment, evidence);
        assertPostedJournals(context, scenario);
        return scenario;
    }

    private static AssetLedgerReconciliation assertCutoff(ConfigurableApplicationContext context,
                                                            long entityId, LocalDate asOf,
                                                            BigDecimal depreciation, BigDecimal impairment) {
        AssetLedgerReconciliation reconciliation = context.getBean(AssetService.class)
                .ledgerReconciliation(ADMIN, entityId, asOf);
        BigDecimal expectedNetCarryingValue = ASSET_COST.subtract(depreciation).subtract(impairment);
        assertEquals(asOf, reconciliation.asOf());
        assertEquals("EUR", reconciliation.currency());
        assertMoney("2000.00", reconciliation.registerGrossCost());
        assertMoney("2000.00", reconciliation.ledgerGrossCost());
        assertMoney("0.00", reconciliation.grossCostVariance());
        assertMoney(depreciation.toPlainString(), reconciliation.registerAccumulatedDepreciation());
        assertMoney(depreciation.toPlainString(), reconciliation.ledgerAccumulatedDepreciation());
        assertMoney("0.00", reconciliation.accumulatedDepreciationVariance());
        assertMoney(impairment.toPlainString(), reconciliation.registerAccumulatedImpairment());
        assertMoney(impairment.toPlainString(), reconciliation.ledgerAccumulatedImpairment());
        assertMoney("0.00", reconciliation.accumulatedImpairmentVariance());
        assertMoney(expectedNetCarryingValue.toPlainString(), reconciliation.registerNetCarryingValue());
        assertMoney(expectedNetCarryingValue.toPlainString(), reconciliation.ledgerNetCarryingValue());
        assertMoney("0.00", reconciliation.netCarryingValueVariance());
        assertTrialBalanceAt(context.getBean(AccountingService.class), entityId, asOf, depreciation, impairment);
        return reconciliation;
    }

    private static List<TrialBalanceRow> assertTrialBalanceAt(AccountingService accounting, long entityId,
                                                               LocalDate asOf, BigDecimal depreciation,
                                                               BigDecimal impairment) {
        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, entityId, asOf);
        assertAccountTotals(rows, accounting, entityId, AccountRole.ACCOUNTS_PAYABLE,
                "0.00", "2400.00", "0.00", "2400.00");
        assertAccountTotals(rows, accounting, entityId, AccountRole.INPUT_VAT,
                "400.00", "0.00", "400.00", "0.00");
        assertAccountTotals(rows, accounting, entityId, AccountRole.EXPENSE,
                "2000.00", "2000.00", "0.00", "0.00");
        assertAccountTotals(rows, accounting, entityId, AccountRole.FIXED_ASSET_COST,
                "2000.00", "0.00", "2000.00", "0.00");
        assertAccountTotals(rows, accounting, entityId, AccountRole.ACCUMULATED_DEPRECIATION,
                "0.00", depreciation.toPlainString(), "0.00", depreciation.toPlainString());
        assertAccountTotals(rows, accounting, entityId, AccountRole.DEPRECIATION_EXPENSE,
                depreciation.toPlainString(), "0.00", depreciation.toPlainString(), "0.00");
        assertAccountTotals(rows, accounting, entityId, AccountRole.ACCUMULATED_IMPAIRMENT,
                "0.00", impairment.toPlainString(), "0.00", impairment.toPlainString());
        assertAccountTotals(rows, accounting, entityId, AccountRole.IMPAIRMENT_LOSS,
                impairment.toPlainString(), "0.00", impairment.toPlainString(), "0.00");
        return rows;
    }

    private static void assertAccountTotals(List<TrialBalanceRow> rows, AccountingService accounting,
                                            long entityId, AccountRole role, String debitTotal,
                                            String creditTotal, String debitBalance, String creditBalance) {
        long accountId = accounting.requireMappedAccount(ADMIN, entityId, role).id();
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElse(null);
        assertMoney(debitTotal, row == null ? BigDecimal.ZERO : row.debitTotal());
        assertMoney(creditTotal, row == null ? BigDecimal.ZERO : row.creditTotal());
        assertMoney(debitBalance, row == null ? BigDecimal.ZERO : row.debitBalance());
        assertMoney(creditBalance, row == null ? BigDecimal.ZERO : row.creditBalance());
    }

    private static void assertPostedJournals(ConfigurableApplicationContext context, Scenario scenario) {
        AccountingService accounting = context.getBean(AccountingService.class);
        PayablesService payables = context.getBean(PayablesService.class);
        PayableInvoice invoice = payables.invoice(ADMIN, scenario.entityId(), scenario.invoiceId());
        assertEquals(PayableInvoiceStatus.POSTED, invoice.status());
        assertEquals(scenario.capitalization().apJournalId(), invoice.journalId());
        assertMoney("2000.00", invoice.netAmount());
        assertMoney("400.00", invoice.taxAmount());
        assertMoney("2400.00", invoice.grossAmount());
        assertMoney("2400.00", invoice.openBalance());
        assertEquals(1, invoice.lines().size());

        assertJournal(accounting, scenario.entityId(), "SUPPLIER-EXPENSE", invoice.reference(),
                CAPITALIZATION_DATE, Map.of(
                        AccountRole.EXPENSE, new ExpectedLine("2000.00", "0.00"),
                        AccountRole.INPUT_VAT, new ExpectedLine("400.00", "0.00"),
                        AccountRole.ACCOUNTS_PAYABLE, new ExpectedLine("0.00", "2400.00")));
        assertJournal(accounting, scenario.entityId(), scenario.capitalization().sourceType(),
                scenario.capitalization().sourceReference(), CAPITALIZATION_DATE, Map.of(
                        AccountRole.FIXED_ASSET_COST, new ExpectedLine("2000.00", "0.00"),
                        AccountRole.EXPENSE, new ExpectedLine("0.00", "2000.00")));
        assertJournal(accounting, scenario.entityId(), scenario.depreciation().sourceType(),
                scenario.depreciation().sourceReference(), DEPRECIATION_DATE, Map.of(
                        AccountRole.DEPRECIATION_EXPENSE, new ExpectedLine("40.00", "0.00"),
                        AccountRole.ACCUMULATED_DEPRECIATION, new ExpectedLine("0.00", "40.00")));
        assertJournal(accounting, scenario.entityId(), scenario.impairment().sourceType(),
                scenario.impairment().sourceReference(), IMPAIRMENT_DATE, Map.of(
                        AccountRole.IMPAIRMENT_LOSS, new ExpectedLine("100.00", "0.00"),
                        AccountRole.ACCUMULATED_IMPAIRMENT, new ExpectedLine("0.00", "100.00")));
    }

    private static void assertJournal(AccountingService accounting, long entityId, String sourceType,
                                     String sourceReference, LocalDate journalDate,
                                     Map<AccountRole, ExpectedLine> expectedLines) {
        FinancialSourceDrilldown source = accounting.sourceJournals(ADMIN, entityId,
                sourceType, sourceReference, 0, 10);
        assertEquals(1L, source.totalJournalCount());
        assertEquals(1, source.journals().entries().size());
        JournalEntry journal = source.journals().entries().getFirst();
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals(entityId, journal.entityId());
        assertEquals(sourceType, journal.sourceType());
        assertEquals(sourceReference, journal.sourceReference());
        assertEquals(journalDate, journal.journalDate());
        assertEquals(expectedLines.size(), journal.lines().size());
        for (Map.Entry<AccountRole, ExpectedLine> expected : expectedLines.entrySet()) {
            long accountId = accounting.requireMappedAccount(ADMIN, entityId, expected.getKey()).id();
            JournalLine line = journal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                    .findFirst().orElseThrow();
            assertMoney(expected.getValue().debit(), line.debit());
            assertMoney(expected.getValue().credit(), line.credit());
        }
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney(debits.toPlainString(), credits);
    }

    private static void ensureAccountMapping(AccountingService accounting, long entityId,
                                             AccountRole role, AccountType type) {
        try {
            accounting.requireMappedAccount(ADMIN, entityId, role);
        } catch (IllegalArgumentException missingMapping) {
            String code = "QA250" + role.ordinal();
            long accountId = accounting.createAccount(ADMIN, entityId, code,
                    "QA REC 250 " + role, type, null);
            accounting.mapAccount(ADMIN, entityId, role, accountId);
        }
    }

    private static BigDecimal expectedDepreciation() {
        return ASSET_COST.multiply(new BigDecimal("24.00"))
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                .divide(new BigDecimal("12"), 2, RoundingMode.HALF_UP);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Clock clock = Clock.fixed(CLOCK_TIME, ZoneOffset.UTC);
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("storefrontClock", clock);
                    beanFactory.registerSingleton("projectsClock", clock);
                    beanFactory.registerSingleton("subscriptionClock", clock);
                    beanFactory.registerSingleton("assetsClock", clock);
                }))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private record ExpectedLine(String debit, String credit) {}

    private record Scenario(long entityId, long invoiceId, long assetId, long depreciationPreviewId,
                            long impairmentPreviewId, PayableInvoice invoice,
                            FixedAssetPostingResult capitalization, FixedAssetChargeResult depreciation,
                            FixedAssetChargeResult impairment, List<AssetLedgerPosting> evidence) {
        private Scenario {
            evidence = List.copyOf(evidence);
        }
    }
}