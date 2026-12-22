// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountMapping;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetImpairmentPreview;
import org.kitchensink.erp.assets.api.AssetLedgerReconciliation;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.FixedAssetChargeResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;

/** Seeds historical acquisitions, monthly charges and impairment through public owner-module operations. */
public final class FixedAssetHistoryPart implements DemoPart {
    private static final String TAX_CATEGORY = "DEMO-STANDARD";
    private static final BigDecimal IMPAIRMENT_AMOUNT = new BigDecimal("100.00");
    private static final int USEFUL_LIFE_MONTHS = 60;
    private static final BigDecimal RESIDUAL_RATE = new BigDecimal("0.10");
    private static final String CATALOG_SKU = "DEMO-SKU-00001";
    private static final String SUPPLIER_REFERENCE = "DEMO-SUP-1";

    private record AccountSpec(AccountRole role, String code, String name, AccountType type) {}
    private record SeededAsset(int number, int firstPeriodIndex, long assetId, String reference) {}

    private static final List<AccountSpec> ASSET_ACCOUNTS = List.of(
            new AccountSpec(AccountRole.INPUT_VAT, "1400", "Recoverable input VAT", AccountType.ASSET),
            new AccountSpec(AccountRole.FIXED_ASSET_COST, "1600", "Fixed-asset cost", AccountType.ASSET),
            new AccountSpec(AccountRole.ACCUMULATED_DEPRECIATION, "1690", "Accumulated depreciation", AccountType.ASSET),
            new AccountSpec(AccountRole.DEPRECIATION_EXPENSE, "6100", "Depreciation expense", AccountType.EXPENSE),
            new AccountSpec(AccountRole.ACCUMULATED_IMPAIRMENT, "1695", "Accumulated impairment", AccountType.ASSET),
            new AccountSpec(AccountRole.IMPAIRMENT_LOSS, "6105", "Impairment loss", AccountType.EXPENSE),
            new AccountSpec(AccountRole.ASSET_DISPOSAL_CLEARING, "1405", "Asset disposal clearing", AccountType.ASSET),
            new AccountSpec(AccountRole.ASSET_DISPOSAL_GAIN, "7400", "Asset disposal gain", AccountType.REVENUE),
            new AccountSpec(AccountRole.ASSET_DISPOSAL_LOSS, "6106", "Asset disposal loss", AccountType.EXPENSE),
            new AccountSpec(AccountRole.ACCOUNTS_PAYABLE, "2100", "Trade payables", AccountType.LIABILITY),
            new AccountSpec(AccountRole.EXPENSE, "5900", "Purchase price variance expense", AccountType.EXPENSE));

    private final String companyCode;
    private final String shortCode;
    private final int companyIndex;
    private final PlatformService platform;
    private final AccountingService accounting;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PayablesService payables;
    private final AssetService assets;
    private final FixedAssetPostingWorkflowService workflow;

    /** Captures the public owner APIs needed for one company's fixed-asset history.
     * @param companyCode legal-entity reference
     * @param shortCode stable fictional document-reference prefix
     * @param companyIndex zero-based entity index for the profile's target split
     * @param platform entity resolution and fiscal-calendar ownership
     * @param accounting account mappings and ledger verification
     * @param crm existing supplier lookup
     * @param catalog active SKU lookup
     * @param payables approved expense-source invoices
     * @param assets fixed-asset register and depreciation previews
     * @param workflow atomic capitalization, depreciation and impairment postings
     */
    public FixedAssetHistoryPart(String companyCode, String shortCode, int companyIndex,
                                 PlatformService platform, AccountingService accounting,
                                 CrmService crm, CatalogService catalog,
                                 PayablesService payables, AssetService assets,
                                 FixedAssetPostingWorkflowService workflow) {
        this.companyCode = companyCode;
        this.shortCode = shortCode;
        this.companyIndex = companyIndex;
        this.platform = platform;
        this.accounting = accounting;
        this.crm = crm;
        this.catalog = catalog;
        this.payables = payables;
        this.assets = assets;
        this.workflow = workflow;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "ASSET-HISTORY-" + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Fixed-asset acquisition and depreciation history for " + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(candidate -> candidate.code().equals(companyCode)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo entity does not exist: " + companyCode));
        int assetCount = DemoTargets.share(context.profile().targets().fixedAssets(), companyIndex);
        if (assetCount == 0) {
            return DemoCounts.NONE;
        }
        List<YearMonth> months = depreciationMonths(context.historyStartsOn(), context.endDate());
        if (months.isEmpty()) {
            throw new IllegalStateException("The selected demo date range has no complete depreciation month.");
        }
        int otherRecords = ensureAccounts(actor, entity.id());
        accounting.requireMappedAccount(actor, entity.id(), AccountRole.EXPENSE);
        accounting.requireMappedAccount(actor, entity.id(), AccountRole.ACCOUNTS_PAYABLE);
        accounting.requireMappedAccount(actor, entity.id(), AccountRole.INPUT_VAT);
        long supplierId = demoSupplierId(actor, entity.id());
        long skuId = demoSkuId(actor, entity.id());
        List<SeededAsset> seededAssets = new ArrayList<>(assetCount);

        for (int number = 0; number < assetCount; number++) {
            int firstPeriodIndex = assetCount == 1 ? 0
                    : number * (months.size() - 1) / (assetCount - 1);
            YearMonth acquiredMonth = months.get(firstPeriodIndex);
            LocalDate acquiredOn = acquiredMonth.atDay(1);
            BigDecimal cost = cost(number);
            BigDecimal residual = cost.multiply(RESIDUAL_RATE);
            String sequence = sequence(number + 1);
            String reference = "DEMO-FA-" + shortCode + "-" + sequence;
            String invoiceReference = "DEMO-FA-INV-" + shortCode + "-" + sequence;
            long assetId = assets.registerAcquisition(actor, entity.id(), reference, skuId, null,
                    invoiceReference, acquiredOn, cost, residual, USEFUL_LIFE_MONTHS,
                    DepreciationMethod.STRAIGHT_LINE, null, null, reference + "-KEY");
            assets.activateAsset(actor, entity.id(), assetId, acquiredOn, "Fictional asset placed in service.");

            long invoiceId = payables.createExpenseInvoice(actor, entity.id(), invoiceReference,
                    invoiceReference + "-KEY", supplierId, acquiredOn, invoiceReference + "-SUP",
                    entity.currency(), "Fictional fixed-asset acquisition",
                    List.of(new ExpenseLineRequest("Fictional workshop equipment", cost, TAX_CATEGORY)));
            payables.submitForApproval(actor, entity.id(), invoiceId, null);
            payables.approve(actor, entity.id(), invoiceId, "Approve fictional fixed-asset acquisition.");
            PayableInvoice approved = payables.invoice(actor, entity.id(), invoiceId);
            if (approved.status() != PayableInvoiceStatus.APPROVED || approved.invoiceDate().isAfter(context.endDate())) {
                throw new IllegalStateException("Demo fixed-asset invoice was not approved inside the history window.");
            }
            FixedAssetPostingResult capitalization = workflow.capitalizeApExpenseLine(actor, entity.id(), assetId,
                    invoiceId, 1, cost, acquiredOn, null);
            PayableInvoice posted = payables.invoice(actor, entity.id(), invoiceId);
            Asset capitalized = assets.asset(actor, entity.id(), assetId);
            if (posted.status() != PayableInvoiceStatus.POSTED || posted.journalId() == null
                    || capitalization.amount().compareTo(cost) != 0
                    || !capitalization.postingDate().equals(acquiredOn)
                    || !invoiceReference.equals(capitalized.acquisitionReference())
                    || capitalized.ledgerStatus() != AssetLedgerStatus.POSTED) {
                throw new IllegalStateException("Workflow did not capitalize the demo asset and its AP invoice.");
            }
            seededAssets.add(new SeededAsset(number, firstPeriodIndex, assetId, reference));
            otherRecords = Math.addExact(otherRecords, 4);
        }

        int impairmentMonthIndex = months.size() / 2;
        int impairments = 0;
        for (SeededAsset seeded : seededAssets) {
            for (int monthIndex = seeded.firstPeriodIndex(); monthIndex < months.size(); monthIndex++) {
                YearMonth month = months.get(monthIndex);
                LocalDate periodStartsOn = month.atDay(1);
                LocalDate periodEndsOn = month.atEndOfMonth();
                if (seeded.number() == 0 && monthIndex == impairmentMonthIndex) {
                    AssetImpairmentPreview preview = assets.recordImpairment(actor, entity.id(), seeded.assetId(),
                            periodStartsOn, IMPAIRMENT_AMOUNT, seeded.reference() + "-IMP-01",
                            "Fictional equipment damage during demo history.", seeded.reference() + "-IMP-KEY");
                    AssetImpairmentPreview approved = assets.approveImpairmentPreview(actor, entity.id(), preview.id());
                    FixedAssetChargeResult charge = workflow.postImpairment(actor, entity.id(), seeded.assetId(),
                            approved.id());
                    if (charge.amount().compareTo(IMPAIRMENT_AMOUNT) != 0
                            || !charge.postingDate().equals(periodStartsOn)) {
                        throw new IllegalStateException("Workflow did not post the demo impairment at its effective date.");
                    }
                    impairments++;
                    otherRecords = Math.addExact(otherRecords, 3);
                }
                String previewKey = seeded.reference() + "-DEPR-" + month.toString().replace("-", "");
                DepreciationPreview preview = assets.previewDepreciation(actor, entity.id(), seeded.assetId(),
                        periodStartsOn, periodEndsOn, previewKey);
                DepreciationPreview approved = assets.approveDepreciationPreview(actor, entity.id(), preview.id());
                if (approved.depreciationAmount().signum() <= 0 || approved.closingCarryingValue().signum() < 0) {
                    throw new IllegalStateException("Demo fixed-asset depreciation did not produce a valid charge.");
                }
                FixedAssetChargeResult charge = workflow.postDepreciation(actor, entity.id(), seeded.assetId(),
                        approved.id());
                if (charge.amount().compareTo(approved.depreciationAmount()) != 0
                        || !charge.postingDate().equals(periodEndsOn)) {
                    throw new IllegalStateException("Workflow depreciation does not match the approved preview.");
                }
                otherRecords = Math.addExact(otherRecords, 3);
            }
        }
        if (impairments != 1) {
            throw new IllegalStateException("Each demo company must have one posted impairment example.");
        }
        verifyLedger(actor, entity.id(), context.endDate());
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                assetCount, otherRecords);
    }

    private int ensureAccounts(Actor actor, long entityId) {
        List<AccountingAccount> accounts = accounting.accounts(actor, entityId, true);
        List<AccountMapping> mappings = accounting.accountMappings(actor, entityId);
        int records = 0;
        for (AccountSpec spec : ASSET_ACCOUNTS) {
            AccountMapping mapping = mappings.stream().filter(row -> row.role() == spec.role())
                    .findFirst().orElse(null);
            if (mapping != null) {
                boolean activeAccount = accounts.stream().anyMatch(row -> row.id() == mapping.accountId());
                if (mapping.accountType() != spec.type() || !activeAccount) {
                    throw new IllegalStateException("Demo asset account mapping is inactive or has the wrong type: "
                            + spec.role());
                }
                continue;
            }
            AccountingAccount account = accounts.stream().filter(row -> row.code().equals(spec.code()))
                    .findFirst().orElse(null);
            long accountId;
            if (account == null) {
                accountId = accounting.createAccount(actor, entityId, spec.code(), spec.name(), spec.type(), null);
                records++;
            } else {
                if (account.type() != spec.type()) {
                    throw new IllegalStateException("Demo asset account has the wrong type: " + spec.code());
                }
                accountId = account.id();
            }
            accounting.mapAccount(actor, entityId, spec.role(), accountId);
            records++;
        }
        return records;
    }

    private long demoSupplierId(Actor actor, long entityId) {
        return crm.searchAccounts(actor, entityId, SUPPLIER_REFERENCE, 0, 100).entries().stream()
                .filter(account -> account.reference().equals(SUPPLIER_REFERENCE)
                        && account.supplierIdentifier() != null)
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo fixed-asset supplier is missing."))
                .id();
    }

    private long demoSkuId(Actor actor, long entityId) {
        return catalog.searchSkus(actor, entityId, CATALOG_SKU, null, null, CatalogLifecycle.ACTIVE,
                        null, 0, 100).entries().stream().filter(sku -> sku.sku().equals(CATALOG_SKU))
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo fixed-asset Catalog SKU is missing."))
                .id();
    }

    private static List<YearMonth> depreciationMonths(LocalDate startsOn, LocalDate endsOn) {
        List<YearMonth> months = new ArrayList<>();
        YearMonth month = YearMonth.from(startsOn);
        if (month.atDay(1).isBefore(startsOn)) {
            month = month.plusMonths(1);
        }
        while (!month.atEndOfMonth().isAfter(endsOn)) {
            months.add(month);
            month = month.plusMonths(1);
        }
        return List.copyOf(months);
    }

    private static BigDecimal cost(int number) {
        return new BigDecimal("2000.00").add(BigDecimal.valueOf(number % 5L)
                .multiply(new BigDecimal("100.00")));
    }

    private static String sequence(int number) {
        return String.format(Locale.ROOT, "%04d", number);
    }

    private void verifyLedger(Actor actor, long entityId, LocalDate endDate) {
        AssetLedgerReconciliation reconciliation = assets.ledgerReconciliation(actor, entityId, endDate);
        if (reconciliation.grossCostVariance().signum() != 0
                || reconciliation.accumulatedDepreciationVariance().signum() != 0
                || reconciliation.accumulatedImpairmentVariance().signum() != 0
                || reconciliation.netCarryingValueVariance().signum() != 0) {
            throw new IllegalStateException("Demo fixed-asset postings do not reconcile to the mapped ledger accounts.");
        }
    }
}