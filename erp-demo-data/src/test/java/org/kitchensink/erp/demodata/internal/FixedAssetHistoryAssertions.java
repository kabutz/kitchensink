// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationPreviewStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoTargets;

/** Independently checks asset source dates, schedules, postings and mapped-ledger reconciliation. */
final class FixedAssetHistoryAssertions {
    private FixedAssetHistoryAssertions() {}

    /** Verifies each company's actual target and all resulting asset ledger evidence.
     * @param actor registered administrator
     * @param run completed demo manifest
     * @param platform entity owner
     * @param assets fixed-asset owner
     * @param accounting ledger owner
     * @return deterministic summaries suitable for fresh-database comparison
     */
    static List<String> assertHistory(Actor actor, DemoRun run, PlatformService platform,
                                      AssetService assets, AccountingService accounting) {
        List<String> summaries = new ArrayList<>();
        long totalAssets = 0;
        for (LegalEntity entity : platform.legalEntities(actor).stream()
                .filter(row -> row.code().startsWith("DEMO-")).sorted(java.util.Comparator.comparing(LegalEntity::code))
                .toList()) {
            int companyIndex = switch (entity.code()) {
                case "DEMO-MFG" -> 0;
                case "DEMO-WHOLESALE" -> 1;
                case "DEMO-RETAIL" -> 2;
                default -> throw new AssertionError("Unexpected demo entity " + entity.code());
            };
            int expectedAssets = DemoTargets.share(run.profile().targets().fixedAssets(), companyIndex);
            List<Asset> entityAssets = assets(actor, assets, entity.id());
            assertEquals(expectedAssets, entityAssets.size(), entity.code() + " asset count");
            totalAssets += entityAssets.size();
            for (Asset asset : entityAssets) {
                assertEquals(AssetStatus.IN_SERVICE, asset.status(), asset.reference());
                assertEquals(AssetLedgerStatus.POSTED, asset.ledgerStatus(), asset.reference());
                assertEquals(asset.reference().replace("DEMO-FA-", "DEMO-FA-INV-"), asset.acquisitionReference(),
                        asset.reference() + " Payables source reference");
                assertTrue(!asset.acquiredOn().isBefore(run.historyStartsOn())
                        && !asset.acquiredOn().isAfter(run.endDate()), asset.reference());
                assertTrue(!asset.inServiceOn().isBefore(asset.acquiredOn())
                        && !asset.inServiceOn().isAfter(run.endDate()), asset.reference());
                assertEquals(0, asset.costAmount().multiply(new java.math.BigDecimal("0.10"))
                        .compareTo(asset.residualValue()), asset.reference() + " residual value");

                List<org.kitchensink.erp.assets.api.DepreciationPreview> previews =
                        assets.depreciationPreviews(actor, entity.id(), asset.id());
                YearMonth lastMonth = YearMonth.from(run.endDate());
                if (lastMonth.atEndOfMonth().isAfter(run.endDate())) {
                    lastMonth = lastMonth.minusMonths(1);
                }
                long expectedMonths = ChronoUnit.MONTHS.between(YearMonth.from(asset.inServiceOn()), lastMonth) + 1;
                assertEquals(expectedMonths, previews.size(), asset.reference() + " monthly previews");
                assertTrue(previews.stream().allMatch(preview -> preview.status()
                        == DepreciationPreviewStatus.APPROVED_PREVIEW), asset.reference());
                assertTrue(previews.stream().allMatch(preview -> !preview.periodEndsOn().isAfter(run.endDate())),
                        asset.reference() + " depreciation cutoff");

                var impairments = assets.impairmentPreviews(actor, entity.id(), asset.id());
                boolean firstCompanyAsset = asset.reference().endsWith("-0001");
                assertEquals(firstCompanyAsset ? 1 : 0, impairments.size(), asset.reference() + " impairment count");
                assertTrue(impairments.stream().allMatch(preview -> preview.status().name().equals("APPROVED_PREVIEW")
                        && !preview.effectiveOn().isAfter(run.endDate())), asset.reference());

                var postings = assets.ledgerPostings(actor, entity.id(), asset.id());
                assertEquals(1, postings.stream().filter(posting -> posting.eventType()
                        == AssetLedgerPostingEventType.CAPITALIZATION).count(), asset.reference());
                assertEquals(expectedMonths, postings.stream().filter(posting -> posting.eventType()
                        == AssetLedgerPostingEventType.DEPRECIATION).count(), asset.reference());
                assertEquals(firstCompanyAsset ? 1 : 0, postings.stream().filter(posting -> posting.eventType()
                        == AssetLedgerPostingEventType.IMPAIRMENT).count(), asset.reference());
                assertTrue(postings.stream().allMatch(posting -> !posting.effectiveOn().isAfter(run.endDate())),
                        asset.reference() + " ledger evidence cutoff");
                summaries.add(entity.code() + "|" + asset.reference() + "|" + asset.acquiredOn() + "|"
                        + asset.costAmount() + "|" + previews.stream().map(preview -> preview.periodStartsOn()
                        + ":" + preview.depreciationAmount()).toList() + "|"
                        + postings.stream().map(posting -> posting.eventType() + ":" + posting.effectiveOn()
                        + ":" + posting.eventAmount()).toList());
            }
            var reconciliation = assets.ledgerReconciliation(actor, entity.id(), run.endDate());
            assertEquals(0, reconciliation.grossCostVariance().signum(), entity.code() + " asset cost ledger");
            assertEquals(0, reconciliation.accumulatedDepreciationVariance().signum(), entity.code() + " depreciation ledger");
            assertEquals(0, reconciliation.accumulatedImpairmentVariance().signum(), entity.code() + " impairment ledger");
            assertEquals(0, reconciliation.netCarryingValueVariance().signum(), entity.code() + " net carrying-value ledger");

            var trialBalance = accounting.trialBalance(actor, entity.id(), run.endDate());
            var debits = trialBalance.stream().map(row -> row.debitTotal())
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            var credits = trialBalance.stream().map(row -> row.creditTotal())
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            assertEquals(0, debits.compareTo(credits), entity.code() + " trial balance");
            var profitAndLoss = accounting.profitAndLoss(actor, entity.id(), run.historyStartsOn(), run.endDate());
            assertTrue(profitAndLoss.rows().stream().anyMatch(row -> row.accountCode().equals("6100")
                            && row.amount().signum() != 0),
                    entity.code() + " posted depreciation expense");
            assertTrue(profitAndLoss.rows().stream().anyMatch(row -> row.accountCode().equals("6105")
                            && row.amount().signum() != 0),
                    entity.code() + " posted impairment expense");
        }
        assertEquals(run.fixedAssets(), totalAssets, "manifest fixed-asset count");
        return List.copyOf(summaries);
    }

    private static List<Asset> assets(Actor actor, AssetService service, long entityId) {
        List<Asset> result = new ArrayList<>();
        for (int page = 0; ; page++) {
            var current = service.searchAssets(actor, entityId, "DEMO-FA-", null, page, 100);
            result.addAll(current.entries());
            if (!current.hasNext()) {
                return List.copyOf(result);
            }
        }
    }
}