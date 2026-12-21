// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetActionReview;
import org.kitchensink.erp.assets.api.AssetDisposalPreview;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerReconciliation;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetTransfer;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.assets.api.AssetImpairmentPreview;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivable;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivableStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.workflow.api.AssetDisposalProceedsRequest;
import org.kitchensink.erp.workflow.api.FixedAssetChargeResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises the public asset posting producers against one file-backed application context. */
final class FixedAssetLifecycleFixture {
    static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    static final long ENTITY_ID = 1L;
    static final LocalDate JANUARY_START = LocalDate.of(2026, 1, 1);
    static final LocalDate JANUARY_END = LocalDate.of(2026, 1, 31);
    static final LocalDate FEBRUARY_START = LocalDate.of(2026, 2, 1);
    static final LocalDate FEBRUARY_END = LocalDate.of(2026, 2, 28);
    static final LocalDate MARCH_START = LocalDate.of(2026, 3, 1);
    static final LocalDate MARCH_END = LocalDate.of(2026, 3, 31);
    static final LocalDate APRIL_START = LocalDate.of(2026, 4, 1);
    static final LocalDate APRIL_END = LocalDate.of(2026, 4, 30);

    private static final BigDecimal COST = new BigDecimal("1200.00");
    private static final BigDecimal MONTHLY_DEPRECIATION = new BigDecimal("240.00");
    private static final BigDecimal IMPAIRMENT = new BigDecimal("100.00");
    private static final BigDecimal APRIL_DEPRECIATION = new BigDecimal("190.00");
    private static final BigDecimal NET_PROCEEDS = new BigDecimal("140.00");
    private static final String TAX_CATEGORY = "E2E07TAX";

    private FixedAssetLifecycleFixture() {}

    static Evidence execute(ConfigurableApplicationContext context, long assetId) {
        PlatformService platform = context.getBean(PlatformService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        AssetService assets = context.getBean(AssetService.class);
        PayablesService payables = context.getBean(PayablesService.class);
        CrmService crm = context.getBean(CrmService.class);
        PricingService pricing = context.getBean(PricingService.class);
        FixedAssetPostingWorkflowService workflow = context.getBean(FixedAssetPostingWorkflowService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);

        ensureOpenPeriod(platform);
        Map<AccountRole, Long> accountIds = configureAccounts(accounting);
        payables.configure(ADMIN, ENTITY_ID, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100000.00"));
        long supplierId = crm.createAccount(ADMIN, ENTITY_ID, "E2E07-SUPPLIER", "Fictional asset supplier",
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, null, "E2E07-VENDOR");
        long customerId = crm.createAccount(ADMIN, ENTITY_ID, "E2E07-BUYER", "Fictional asset buyer",
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, "E2E07-CUSTOMER", null);
        pricing.createTaxCategory(ADMIN, ENTITY_ID, TAX_CATEGORY, "E2E-07 illustrative VAT");
        pricing.createTaxRule(ADMIN, ENTITY_ID, TAX_CATEGORY, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));

        Asset asset = assets.asset(ADMIN, ENTITY_ID, assetId);
        assertEquals(AssetLedgerStatus.NOT_POSTED, asset.ledgerStatus());
        assertEquals(COST, asset.costAmount());
        assertEquals("EUR", asset.currency());
        String invoiceReference = "E2E07-AP-1";
        long invoiceId = payables.createExpenseInvoice(ADMIN, ENTITY_ID, invoiceReference, "E2E07-AP-KEY-1",
                supplierId, LocalDate.of(2026, 1, 5), "E2E07-SUPPLIER-INVOICE", "EUR",
                "Fictional equipment for the fixed-asset acceptance scenario",
                List.of(new ExpenseLineRequest("Fictional workshop press", COST, TAX_CATEGORY)));
        payables.submitForApproval(ADMIN, ENTITY_ID, invoiceId, null);
        payables.approve(ADMIN, ENTITY_ID, invoiceId, "Approve E2E-07 asset invoice");
        PayableInvoice approvedInvoice = payables.invoice(ADMIN, ENTITY_ID, invoiceId);
        assertEquals(PayableInvoiceStatus.APPROVED, approvedInvoice.status());
        assertEquals(PayableMatchStatus.MATCHED, approvedInvoice.matchStatus());
        assertEquals(new BigDecimal("240.00"), approvedInvoice.taxAmount());
        assertEquals(new BigDecimal("1440.00"), approvedInvoice.grossAmount());

        FixedAssetPostingResult capitalization = workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetId,
                invoiceId, 1, COST, approvedInvoice.invoiceDate(), null);
        assertEquals(invoiceId, capitalization.invoiceId());
        assertTrue(capitalization.apPostedByWorkflow());
        assertEquals("FA-CAPITALIZATION", capitalization.sourceType());
        assertEquals("AP:" + invoiceId + ":LINE:1:ASSET:" + assetId, capitalization.sourceReference());
        assertEquals(PayableInvoiceStatus.POSTED, payables.invoice(ADMIN, ENTITY_ID, invoiceId).status());
        assertJournal(accounting, capitalization.reclassJournalId(), capitalization.sourceType(),
                capitalization.sourceReference(), LocalDate.of(2026, 1, 5), accountIds, null,
                line(AccountRole.FIXED_ASSET_COST, COST, BigDecimal.ZERO, null),
                line(AccountRole.EXPENSE, BigDecimal.ZERO, COST, null));
        assertReconciled(assets, JANUARY_END, COST, BigDecimal.ZERO, BigDecimal.ZERO);
        assertBalance(accounting, accountIds, JANUARY_END, AccountRole.FIXED_ASSET_COST, COST, BigDecimal.ZERO);
        assertBalance(accounting, accountIds, JANUARY_END, AccountRole.ACCOUNTS_PAYABLE,
                BigDecimal.ZERO, new BigDecimal("1440.00"));
        assertBalance(accounting, accountIds, JANUARY_END, AccountRole.INPUT_VAT,
                new BigDecimal("240.00"), BigDecimal.ZERO);
        assertBalance(accounting, accountIds, JANUARY_END, AccountRole.EXPENSE, BigDecimal.ZERO, BigDecimal.ZERO);

        DepreciationPreview januaryPreview = approvedDepreciation(assets, assetId, JANUARY_START, JANUARY_END,
                "E2E07-DEPR-2026-01");
        assertMoney(januaryPreview.depreciationAmount(), MONTHLY_DEPRECIATION);
        FixedAssetChargeResult januaryCharge = workflow.postDepreciation(ADMIN, ENTITY_ID, assetId,
                januaryPreview.id());
        assertChargeJournal(accounting, accountIds, januaryCharge, AccountRole.DEPRECIATION_EXPENSE,
                AccountRole.ACCUMULATED_DEPRECIATION, MONTHLY_DEPRECIATION, null);
        assertReconciled(assets, JANUARY_END, COST, MONTHLY_DEPRECIATION, BigDecimal.ZERO);
        assertBalance(accounting, accountIds, JANUARY_END, AccountRole.ACCUMULATED_DEPRECIATION,
                BigDecimal.ZERO, MONTHLY_DEPRECIATION);
        assertBalance(accounting, accountIds, JANUARY_END, AccountRole.DEPRECIATION_EXPENSE,
                MONTHLY_DEPRECIATION, BigDecimal.ZERO);

        long costCenterId = accounting.createCostCenter(ADMIN, ENTITY_ID, "E2E07-CENTER", "Fictional press line");
        AssetActionReview transferReview = assets.reviewTransfer(ADMIN, ENTITY_ID, assetId, costCenterId,
                FEBRUARY_START);
        AssetTransfer transfer = assets.confirmTransfer(ADMIN, ENTITY_ID, assetId, costCenterId, FEBRUARY_START,
                "Move the fictional press to its operating line", "E2E07-TRANSFER-1", transferReview.revision());
        assertEquals(costCenterId, transfer.toCostCenterId());

        DepreciationPreview februaryPreview = approvedDepreciation(assets, assetId, FEBRUARY_START, FEBRUARY_END,
                "E2E07-DEPR-2026-02");
        assertMoney(februaryPreview.depreciationAmount(), MONTHLY_DEPRECIATION);
        FixedAssetChargeResult februaryCharge = workflow.postDepreciation(ADMIN, ENTITY_ID, assetId,
                februaryPreview.id());
        assertChargeJournal(accounting, accountIds, februaryCharge, AccountRole.DEPRECIATION_EXPENSE,
                AccountRole.ACCUMULATED_DEPRECIATION, MONTHLY_DEPRECIATION, costCenterId);
        DepreciationPreview marchPreview = approvedDepreciation(assets, assetId, MARCH_START, MARCH_END,
                "E2E07-DEPR-2026-03");
        assertMoney(marchPreview.depreciationAmount(), MONTHLY_DEPRECIATION);
        FixedAssetChargeResult marchCharge = workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, marchPreview.id());
        assertChargeJournal(accounting, accountIds, marchCharge, AccountRole.DEPRECIATION_EXPENSE,
                AccountRole.ACCUMULATED_DEPRECIATION, MONTHLY_DEPRECIATION, costCenterId);
        assertReconciled(assets, MARCH_END, COST, new BigDecimal("720.00"), BigDecimal.ZERO);
        assertBalance(accounting, accountIds, MARCH_END, AccountRole.ACCUMULATED_DEPRECIATION,
                BigDecimal.ZERO, new BigDecimal("720.00"));

        AssetImpairmentPreview impairmentPreview = assets.recordImpairment(ADMIN, ENTITY_ID, assetId, APRIL_START,
                IMPAIRMENT, "E2E07-IMPAIRMENT-1", "Fictional equipment value impairment",
                "E2E07-IMPAIRMENT-KEY-1");
        assets.approveImpairmentPreview(ADMIN, ENTITY_ID, impairmentPreview.id());
        FixedAssetChargeResult impairmentCharge = workflow.postImpairment(ADMIN, ENTITY_ID, assetId,
                impairmentPreview.id());
        assertChargeJournal(accounting, accountIds, impairmentCharge, AccountRole.IMPAIRMENT_LOSS,
                AccountRole.ACCUMULATED_IMPAIRMENT, IMPAIRMENT, costCenterId);
        assertReconciled(assets, APRIL_START, COST, new BigDecimal("720.00"), IMPAIRMENT);
        assertBalance(accounting, accountIds, APRIL_START, AccountRole.ACCUMULATED_IMPAIRMENT,
                BigDecimal.ZERO, IMPAIRMENT);
        assertBalance(accounting, accountIds, APRIL_START, AccountRole.IMPAIRMENT_LOSS,
                IMPAIRMENT, BigDecimal.ZERO);

        DepreciationPreview aprilPreview = approvedDepreciation(assets, assetId, APRIL_START, APRIL_END,
                "E2E07-DEPR-2026-04");
        assertMoney(aprilPreview.depreciationAmount(), APRIL_DEPRECIATION);
        FixedAssetChargeResult aprilCharge = workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, aprilPreview.id());
        assertChargeJournal(accounting, accountIds, aprilCharge, AccountRole.DEPRECIATION_EXPENSE,
                AccountRole.ACCUMULATED_DEPRECIATION, APRIL_DEPRECIATION, costCenterId);
        assertReconciled(assets, APRIL_END, COST, new BigDecimal("910.00"), IMPAIRMENT);

        AssetActionReview disposalReview = assets.reviewDisposal(ADMIN, ENTITY_ID, assetId, APRIL_END, NET_PROCEEDS);
        AssetDisposalPreview disposal = assets.confirmDisposal(ADMIN, ENTITY_ID, assetId, APRIL_END, NET_PROCEEDS,
                "E2E07-DISPOSAL-1", "Fictional sale of the workshop press", "E2E07-DISPOSAL-KEY-1",
                disposalReview.revision());
        assertMoney(disposal.carryingValue(), new BigDecimal("190.00"));
        assertMoney(disposal.estimatedGainLoss(), new BigDecimal("-50.00"));
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());

        String disposalSourceReference = "ASSET:" + assetId + ":DISPOSAL:" + disposal.id();
        AssetDisposalProceedsRequest proceedsRequest = new AssetDisposalProceedsRequest(customerId,
                "SALE-E2E07-1", TAX_CATEGORY);
        long lossAccountId = accountIds.get(AccountRole.ASSET_DISPOSAL_LOSS);
        accounting.clearAccountMapping(ADMIN, ENTITY_ID, AccountRole.ASSET_DISPOSAL_LOSS);
        int auditCountBeforeFailure = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), proceedsRequest));
        assertEquals(auditCountBeforeFailure, platform.audit(ADMIN).size());
        assertEquals(0, accounting.sourceJournals(ADMIN, ENTITY_ID, "FA-DISPOSAL",
                disposalSourceReference, 0, 20).totalJournalCount());
        assertEquals(0, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).stream()
                .filter(posting -> posting.eventType() == AssetLedgerPostingEventType.DISPOSAL).count());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());
        assertReconciled(assets, APRIL_END, COST, new BigDecimal("910.00"), IMPAIRMENT);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.assetDisposalReceivableForDisposal(ADMIN, ENTITY_ID, disposal.id()));
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.ASSET_DISPOSAL_LOSS, lossAccountId);

        FixedAssetPostingResult disposalPosting = workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(),
                proceedsRequest);
        AssetDisposalReceivable receivable = receivables.assetDisposalReceivableForDisposal(
                ADMIN, ENTITY_ID, disposal.id());
        assertEquals(AssetDisposalReceivableStatus.POSTED, receivable.status());
        assertEquals(customerId, receivable.crmAccountId());
        assertEquals(proceedsRequest.buyerObligationReference(), receivable.buyerObligationReference());
        assertMoney(receivable.netProceeds(), NET_PROCEEDS);
        assertMoney(receivable.taxAmount(), new BigDecimal("28.00"));
        assertMoney(receivable.grossAmount(), new BigDecimal("168.00"));
        assertMoney(receivable.openBalance(), new BigDecimal("168.00"));
        assertMoney(disposalPosting.amount(), new BigDecimal("190.00"));
        assertEquals(receivable.invoiceId(), disposalPosting.invoiceId());
        assertEquals(receivable.journalId(), disposalPosting.apJournalId());
        assertTrue(disposalPosting.apPostedByWorkflow());
        assertEquals(disposalSourceReference, disposalPosting.sourceReference());
        assertDisposalJournals(accounting, accountIds, disposalPosting, receivable, costCenterId);
        assertReconciled(assets, APRIL_END, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(AssetLedgerStatus.DISPOSAL_POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());
        assertFinalTrialBalance(accounting, accountIds);
        assertEquals(1, accounting.sourceJournals(ADMIN, ENTITY_ID, "FA-DISPOSAL",
                disposalSourceReference, 0, 20).totalJournalCount());
        assertEquals(1, accounting.sourceJournals(ADMIN, ENTITY_ID, "ASSET-DISPOSAL-AR",
                receivable.reference(), 0, 20).totalJournalCount());
        assertThrows(SecurityException.class,
                () -> workflow.postDisposal(VIEWER, ENTITY_ID, assetId, disposal.id(), proceedsRequest));
        int auditCountAfterCommit = platform.audit(ADMIN).size();
        assertTrue(auditCountAfterCommit > auditCountBeforeFailure);

        return new Evidence(assetId, invoiceId, costCenterId, accountIds, januaryPreview, februaryPreview,
                marchPreview, aprilPreview, impairmentPreview, transfer, disposal, proceedsRequest,
                capitalization, januaryCharge, februaryCharge, marchCharge, aprilCharge, impairmentCharge,
                disposalPosting, receivable, auditCountAfterCommit);
    }

    static void replay(ConfigurableApplicationContext context, Evidence evidence) {
        PlatformService platform = context.getBean(PlatformService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        AssetService assets = context.getBean(AssetService.class);
        FixedAssetPostingWorkflowService workflow = context.getBean(FixedAssetPostingWorkflowService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        int auditsBefore = platform.audit(ADMIN).size();
        assertEquals(evidence.auditCountAfterCommit(), auditsBefore);

        FixedAssetPostingResult capitalization = workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                evidence.assetId(), evidence.invoiceId(), 1, COST, LocalDate.of(2026, 1, 5), null);
        assertEquals(evidence.capitalization(), capitalization);
        assertEquals(evidence.januaryCharge(), workflow.postDepreciation(ADMIN, ENTITY_ID, evidence.assetId(),
                evidence.januaryPreview().id()));
        assertEquals(evidence.februaryCharge(), workflow.postDepreciation(ADMIN, ENTITY_ID, evidence.assetId(),
                evidence.februaryPreview().id()));
        assertEquals(evidence.marchCharge(), workflow.postDepreciation(ADMIN, ENTITY_ID, evidence.assetId(),
                evidence.marchPreview().id()));
        assertEquals(evidence.impairmentCharge(), workflow.postImpairment(ADMIN, ENTITY_ID, evidence.assetId(),
                evidence.impairmentPreview().id()));
        assertEquals(evidence.aprilCharge(), workflow.postDepreciation(ADMIN, ENTITY_ID, evidence.assetId(),
                evidence.aprilPreview().id()));
        assertEquals(evidence.disposalPosting(), workflow.postDisposal(ADMIN, ENTITY_ID, evidence.assetId(),
                evidence.disposal().id(), evidence.proceedsRequest()));
        assertEquals(List.of(evidence.transfer()), assets.transfers(ADMIN, ENTITY_ID, evidence.assetId()));
        AssetDisposalReceivable receivable = receivables.assetDisposalReceivableForDisposal(
                ADMIN, ENTITY_ID, evidence.disposal().id());
        assertEquals(evidence.receivable(), receivable);
        assertEquals(1, assets.ledgerPostings(ADMIN, ENTITY_ID, evidence.assetId()).stream()
                .filter(posting -> posting.eventType() == AssetLedgerPostingEventType.DISPOSAL).count());
        assertEquals(1, accounting.sourceJournals(ADMIN, ENTITY_ID, "FA-DISPOSAL",
                evidence.disposalPosting().sourceReference(), 0, 20).totalJournalCount());
        assertEquals(1, accounting.sourceJournals(ADMIN, ENTITY_ID, "ASSET-DISPOSAL-AR",
                receivable.reference(), 0, 20).totalJournalCount());
        assertReconciled(assets, APRIL_END, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        assertFinalTrialBalance(accounting, evidence.accountIds());
        assertEquals(auditsBefore, platform.audit(ADMIN).size());
    }

    private static void ensureOpenPeriod(PlatformService platform) {
        List<FiscalPeriod> periods = platform.fiscalPeriods(ADMIN, ENTITY_ID);
        boolean coversScenario = periods.stream().anyMatch(period -> !period.closed()
                && !period.startsOn().isAfter(JANUARY_START) && !period.endsOn().isBefore(APRIL_END));
        if (coversScenario) {
            return;
        }
        boolean overlapsScenario = periods.stream().anyMatch(period -> !period.startsOn().isAfter(APRIL_END)
                && !period.endsOn().isBefore(JANUARY_START));
        if (overlapsScenario) {
            throw new IllegalStateException("The disposable E2E database has an overlapping non-open 2026 period.");
        }
        platform.createFiscalPeriod(ADMIN, ENTITY_ID, "E2E07-FY26", JANUARY_START,
                LocalDate.of(2026, 12, 31));
    }

    private static Map<AccountRole, Long> configureAccounts(AccountingService accounting) {
        Map<AccountRole, AccountType> roles = new EnumMap<>(AccountRole.class);
        roles.put(AccountRole.ACCOUNTS_PAYABLE, AccountType.LIABILITY);
        roles.put(AccountRole.ACCOUNTS_RECEIVABLE, AccountType.ASSET);
        roles.put(AccountRole.ASSET_DISPOSAL_CLEARING, AccountType.ASSET);
        roles.put(AccountRole.ASSET_DISPOSAL_GAIN, AccountType.REVENUE);
        roles.put(AccountRole.ASSET_DISPOSAL_LOSS, AccountType.EXPENSE);
        roles.put(AccountRole.ACCUMULATED_DEPRECIATION, AccountType.ASSET);
        roles.put(AccountRole.ACCUMULATED_IMPAIRMENT, AccountType.ASSET);
        roles.put(AccountRole.DEPRECIATION_EXPENSE, AccountType.EXPENSE);
        roles.put(AccountRole.EXPENSE, AccountType.EXPENSE);
        roles.put(AccountRole.FIXED_ASSET_COST, AccountType.ASSET);
        roles.put(AccountRole.IMPAIRMENT_LOSS, AccountType.EXPENSE);
        roles.put(AccountRole.INPUT_VAT, AccountType.ASSET);
        roles.put(AccountRole.OUTPUT_VAT, AccountType.LIABILITY);

        Map<AccountRole, Long> accountIds = new EnumMap<>(AccountRole.class);
        for (Map.Entry<AccountRole, AccountType> entry : roles.entrySet()) {
            accountIds.put(entry.getKey(), ensureMappedAccount(accounting, entry.getKey(), entry.getValue()));
        }
        return Map.copyOf(accountIds);
    }

    private static long ensureMappedAccount(AccountingService accounting, AccountRole role, AccountType type) {
        try {
            AccountingAccount mapped = accounting.requireMappedAccount(ADMIN, ENTITY_ID, role);
            assertEquals(type, mapped.type(), role.name());
            return mapped.id();
        } catch (IllegalArgumentException unmapped) {
            String code = "E2E07-" + String.format(Locale.ROOT, "%02d", role.ordinal());
            long accountId = accounting.createAccount(ADMIN, ENTITY_ID, code,
                    "E2E-07 " + role.name().replace('_', ' '), type, null);
            accounting.mapAccount(ADMIN, ENTITY_ID, role, accountId);
            return accountId;
        }
    }

    private static DepreciationPreview approvedDepreciation(AssetService assets, long assetId,
                                                             LocalDate startsOn, LocalDate endsOn, String key) {
        DepreciationPreview preview = assets.previewDepreciation(ADMIN, ENTITY_ID, assetId, startsOn, endsOn, key);
        return assets.approveDepreciationPreview(ADMIN, ENTITY_ID, preview.id());
    }

    private static void assertReconciled(AssetService assets, LocalDate asOf, BigDecimal cost,
                                         BigDecimal depreciation, BigDecimal impairment) {
        AssetLedgerReconciliation reconciliation = assets.ledgerReconciliation(ADMIN, ENTITY_ID, asOf);
        BigDecimal carrying = cost.subtract(depreciation).subtract(impairment);
        assertMoney(reconciliation.registerGrossCost(), cost);
        assertMoney(reconciliation.ledgerGrossCost(), cost);
        assertMoney(reconciliation.grossCostVariance(), BigDecimal.ZERO);
        assertMoney(reconciliation.registerAccumulatedDepreciation(), depreciation);
        assertMoney(reconciliation.ledgerAccumulatedDepreciation(), depreciation);
        assertMoney(reconciliation.accumulatedDepreciationVariance(), BigDecimal.ZERO);
        assertMoney(reconciliation.registerAccumulatedImpairment(), impairment);
        assertMoney(reconciliation.ledgerAccumulatedImpairment(), impairment);
        assertMoney(reconciliation.accumulatedImpairmentVariance(), BigDecimal.ZERO);
        assertMoney(reconciliation.registerNetCarryingValue(), carrying);
        assertMoney(reconciliation.ledgerNetCarryingValue(), carrying);
        assertMoney(reconciliation.netCarryingValueVariance(), BigDecimal.ZERO);
    }

    private static void assertFinalTrialBalance(AccountingService accounting, Map<AccountRole, Long> accountIds) {
        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, ENTITY_ID, APRIL_END);
        assertBalance(rows, accountIds, AccountRole.ACCOUNTS_PAYABLE, BigDecimal.ZERO, new BigDecimal("1440.00"));
        assertBalance(rows, accountIds, AccountRole.ACCOUNTS_RECEIVABLE, new BigDecimal("168.00"), BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.ACCUMULATED_DEPRECIATION, BigDecimal.ZERO, BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.ACCUMULATED_IMPAIRMENT, BigDecimal.ZERO, BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.ASSET_DISPOSAL_CLEARING, BigDecimal.ZERO, BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.ASSET_DISPOSAL_LOSS, new BigDecimal("50.00"), BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.DEPRECIATION_EXPENSE, new BigDecimal("910.00"), BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.EXPENSE, BigDecimal.ZERO, BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.FIXED_ASSET_COST, BigDecimal.ZERO, BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.IMPAIRMENT_LOSS, new BigDecimal("100.00"), BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.INPUT_VAT, new BigDecimal("240.00"), BigDecimal.ZERO);
        assertBalance(rows, accountIds, AccountRole.OUTPUT_VAT, BigDecimal.ZERO, new BigDecimal("28.00"));
        BigDecimal debits = rows.stream().map(TrialBalanceRow::debitTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = rows.stream().map(TrialBalanceRow::creditTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney(debits, credits);
    }

    private static void assertBalance(AccountingService accounting, Map<AccountRole, Long> accountIds,
                                      LocalDate asOf, AccountRole role, BigDecimal debit, BigDecimal credit) {
        assertBalance(accounting.trialBalance(ADMIN, ENTITY_ID, asOf), accountIds, role, debit, credit);
    }

    private static void assertBalance(List<TrialBalanceRow> rows, Map<AccountRole, Long> accountIds,
                                      AccountRole role, BigDecimal debit, BigDecimal credit) {
        long accountId = accountIds.get(role);
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElseThrow(() -> new AssertionError("Missing trial-balance account for " + role));
        assertMoney(row.debitBalance(), debit);
        assertMoney(row.creditBalance(), credit);
    }


    private static void assertChargeJournal(AccountingService accounting, Map<AccountRole, Long> accountIds,
                                            FixedAssetChargeResult result, AccountRole debitRole,
                                            AccountRole creditRole, BigDecimal amount, Long costCenterId) {
        assertJournal(accounting, result.journalId(), result.sourceType(), result.sourceReference(),
                result.postingDate(), accountIds, line(debitRole, amount, BigDecimal.ZERO, costCenterId),
                line(creditRole, BigDecimal.ZERO, amount, costCenterId));
    }

    private static void assertDisposalJournals(AccountingService accounting, Map<AccountRole, Long> accountIds,
                                               FixedAssetPostingResult disposalPosting,
                                               AssetDisposalReceivable receivable, long costCenterId) {
        assertJournal(accounting, disposalPosting.reclassJournalId(), "FA-DISPOSAL",
                disposalPosting.sourceReference(), APRIL_END, accountIds,
                line(AccountRole.ACCUMULATED_DEPRECIATION, new BigDecimal("910.00"), BigDecimal.ZERO, costCenterId),
                line(AccountRole.ACCUMULATED_IMPAIRMENT, new BigDecimal("100.00"), BigDecimal.ZERO, costCenterId),
                line(AccountRole.ASSET_DISPOSAL_CLEARING, new BigDecimal("140.00"), BigDecimal.ZERO, costCenterId),
                line(AccountRole.ASSET_DISPOSAL_LOSS, new BigDecimal("50.00"), BigDecimal.ZERO, costCenterId),
                line(AccountRole.FIXED_ASSET_COST, BigDecimal.ZERO, COST, costCenterId));
        assertJournal(accounting, receivable.journalId(), "ASSET-DISPOSAL-AR", receivable.reference(), APRIL_END,
                accountIds, line(AccountRole.ACCOUNTS_RECEIVABLE, new BigDecimal("168.00"), BigDecimal.ZERO, null),
                line(AccountRole.ASSET_DISPOSAL_CLEARING, BigDecimal.ZERO, new BigDecimal("140.00"), null),
                line(AccountRole.OUTPUT_VAT, BigDecimal.ZERO, new BigDecimal("28.00"), null));
    }

    private static void assertJournal(AccountingService accounting, long journalId, String sourceType,
                                      String sourceReference, LocalDate date, Map<AccountRole, Long> accountIds,
                                      ExpectedLine... expectedLines) {
        JournalEntry journal = accounting.journal(ADMIN, ENTITY_ID, journalId);
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals(sourceType, journal.sourceType());
        assertEquals(sourceReference, journal.sourceReference());
        assertEquals(date, journal.journalDate());
        assertEquals(expectedLines.length, journal.lines().size());
        for (ExpectedLine expected : expectedLines) {
            List<JournalLine> matches = journal.lines().stream()
                    .filter(line -> line.accountId() == accountIds.get(expected.role())).toList();
            assertEquals(1, matches.size(), expected.role().name());
            JournalLine actual = matches.getFirst();
            assertMoney(actual.debit(), expected.debit());
            assertMoney(actual.credit(), expected.credit());
            assertEquals(expected.costCenterId(), actual.costCenterId(), expected.role().name());
        }
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney(debits, credits);
    }

    private static ExpectedLine line(AccountRole role, BigDecimal debit, BigDecimal credit, Long costCenterId) {
        return new ExpectedLine(role, debit, credit, costCenterId);
    }


    private static void assertMoney(BigDecimal actual, BigDecimal expected) {
        assertNotNull(actual);
        assertEquals(0, actual.compareTo(expected), () -> "expected " + expected + " but got " + actual);
    }

    record Evidence(long assetId, long invoiceId, long costCenterId, Map<AccountRole, Long> accountIds,
                    DepreciationPreview januaryPreview, DepreciationPreview februaryPreview,
                    DepreciationPreview marchPreview, DepreciationPreview aprilPreview,
                    AssetImpairmentPreview impairmentPreview, AssetTransfer transfer,
                    AssetDisposalPreview disposal, AssetDisposalProceedsRequest proceedsRequest,
                    FixedAssetPostingResult capitalization, FixedAssetChargeResult januaryCharge,
                    FixedAssetChargeResult februaryCharge, FixedAssetChargeResult marchCharge,
                    FixedAssetChargeResult aprilCharge, FixedAssetChargeResult impairmentCharge,
                    FixedAssetPostingResult disposalPosting, AssetDisposalReceivable receivable,
                    int auditCountAfterCommit) {
        Evidence {
            accountIds = Map.copyOf(accountIds);
        }
    }

    private record ExpectedLine(AccountRole role, BigDecimal debit, BigDecimal credit, Long costCenterId) {}
}