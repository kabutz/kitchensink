// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.Shipment;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.fulfillment.api.TrackingEventType;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryTraceEntry;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetService;

/** Reconciles every seeded serial from opening stock through delivery, paid invoice, COGS and warranty asset. */
final class SerialSalesHistoryAssertions {
    private static final List<Company> COMPANIES = List.of(
            new Company("DEMO-MFG", "MFG", "DEMO-TRADE", PricingChannel.WHOLESALE),
            new Company("DEMO-WHOLESALE", "WHL", "DEMO-TRADE", PricingChannel.WHOLESALE),
            new Company("DEMO-RETAIL", "RTL", "DEMO-RETAIL", PricingChannel.B2C));

    private SerialSalesHistoryAssertions() {}

    /** Verifies the scaled serial lifecycle against the public owner APIs and posted COGS journals.
     * @param actor administrator reading the fixture
     * @param run completed demo run
     * @param platform entity owner
     * @param sales Sales order owner
     * @param pricing entity-owned price-book owner
     * @param fulfillment shipment and delivery-proof owner
     * @param inventory physical serial and movement owner
     * @param receivables invoice and payment owner
     * @param installedAssets warranty-backed asset owner
     * @param accounting posted COGS journal owner
     * @return deterministic per-company reconciliation summaries
     */
    static List<String> assertHistory(Actor actor, DemoRun run, PlatformService platform, SalesService sales,
            PricingService pricing, FulfillmentService fulfillment, InventoryService inventory,
            ReceivablesService receivables, InstalledAssetService installedAssets, AccountingService accounting) {
        int expectedCount = SerialSalesAssetHistoryPart.serialOrderCount(run.profile());
        List<String> summaries = new ArrayList<>();
        for (Company company : COMPANIES) {
            LegalEntity entity = platform.legalEntities(actor).stream()
                    .filter(candidate -> candidate.code().equals(company.entityCode()))
                    .findFirst().orElseThrow();
            var assetPage = installedAssets.searchInstalledAssets(actor, entity.id(),
                    "DEMO-SS-" + company.code() + "-", 0, 100);
            assertFalse(assetPage.hasNext(), company.entityCode());
            assertEquals(expectedCount, assetPage.entries().size(), company.entityCode() + " installed serial count");
            List<ReceivableInvoice> invoices = receivables.searchInvoices(actor, entity.id(),
                    "DEMO-SS-INV-" + company.code() + "-", null, 0, 100).entries();
            List<ReceivablePayment> payments = receivables.searchPayments(actor, entity.id(),
                    "DEMO-SS-PAY-" + company.code() + "-", null, 0, 100).entries();
            assertEquals(expectedCount, invoices.size(), company.entityCode() + " serial invoice count");
            assertEquals(expectedCount, payments.size(), company.entityCode() + " serial payment count");

            Set<String> seenSerials = new HashSet<>();
            BigDecimal totalCogs = BigDecimal.ZERO.setScale(2);
            for (var listedAsset : assetPage.entries()) {
                InstalledAsset asset = installedAssets.installedAsset(actor, entity.id(), listedAsset.id());
                var snapshot = asset.snapshot();
                String serial = snapshot.serialCode();
                assertTrue(serial.startsWith("DEMO-SS-" + company.code() + "-"), serial);
                assertTrue(seenSerials.add(serial), "duplicate installed serial: " + serial);
                assertEquals(entity.id(), snapshot.entityId());
                assertTrue(snapshot.excludedIssueCodes().containsAll(
                        Set.of("MISUSE", "UNAUTHORISED_MODIFICATION")));
                assertTrue(asset.warrantyEvidenceReference().startsWith("DEMO-SS-WARRANTY-"));

                SalesOrder order = sales.order(actor, entity.id(), snapshot.sourceSalesOrderId());
                assertEquals(SalesOrderStatus.FULFILLED, order.status(), order.reference());
                assertTrue(order.reference().startsWith("DEMO-SS-ORDER-" + company.code() + "-"), order.reference());
                assertTrue(pricing.searchPriceBooks(actor, entity.id(), company.priceBookCode(),
                        company.priceChannel(), PricingStatus.ACTIVE, 0, 10).entries().stream()
                        .anyMatch(book -> book.id() == order.priceBookId()), order.reference());
                assertFalse(order.orderDate().isBefore(run.historyStartsOn()), order.reference());
                assertFalse(order.orderDate().isAfter(run.endDate()), order.reference());
                assertEquals(order.reference(), asset.sourceSalesOrderReference());

                Shipment shipment = fulfillment.shipment(actor, entity.id(), snapshot.sourceShipmentId());
                assertEquals("DELIVERED", shipment.status(), shipment.reference());
                assertEquals(order.id(), shipment.salesOrderId());
                assertEquals(order.reference(), shipment.salesOrderReference());
                assertEquals(shipment.reference(), asset.sourceShipmentReference());
                var deliveryProof = shipment.events().stream()
                        .filter(event -> event.type() == TrackingEventType.DELIVERED).findFirst().orElseThrow();
                assertFalse(deliveryProof.proofReference().isBlank(), shipment.reference());
                java.time.LocalDate deliveredOn = deliveryProof.occurredAt()
                        .atZone(java.time.ZoneOffset.UTC).toLocalDate();
                assertFalse(deliveredOn.isAfter(run.endDate()), shipment.reference());
                assertEquals(deliveredOn, snapshot.coverageStartsOn());
                assertEquals(deliveredOn.plusYears(2), snapshot.coverageEndsOnInclusive());

                List<FulfillmentStockEffect> effects = fulfillment.shipmentStockEffects(actor, entity.id(), shipment.id());
                FulfillmentStockEffect effect = effects.stream().filter(candidate -> serial.equals(candidate.serialCode()))
                        .findFirst().orElseThrow();
                assertEquals(1, effects.size(), shipment.reference());
                assertEquals(snapshot.skuId(), effect.skuId());
                assertEquals(serial, effect.batchCode());
                assertEquals(StockEffectType.SHIPMENT_ISSUE, effect.type());
                assertEquals(0, effect.quantity().compareTo(BigDecimal.ONE));
                assertTrue(effect.stockValueChange().signum() < 0, shipment.reference());
                BigDecimal cogs = effect.stockValueChange().negate();
                var cogsAccount = accounting.requireMappedAccount(actor, entity.id(), AccountRole.COGS);
                var inventoryAccount = accounting.requireMappedAccount(actor, entity.id(), AccountRole.INVENTORY);
                var drilldown = accounting.sourceJournals(actor, entity.id(), "SHIPMENT_COGS",
                        effect.inventoryMovementId() + ":" + effect.inventoryMovementLineNumber(), 0, 10);
                assertEquals(1, drilldown.totalJournalCount(), shipment.reference());
                JournalEntry journal = drilldown.journals().entries().getFirst();
                assertEquals(JournalStatus.POSTED, journal.status());
                assertEquals(effect.movementDate(), journal.journalDate());
                assertEquals(entity.currency(), journal.currency());
                assertJournalLine(journal, cogsAccount.id(), cogs, BigDecimal.ZERO);
                assertJournalLine(journal, inventoryAccount.id(), BigDecimal.ZERO, cogs);
                totalCogs = totalCogs.add(cogs);

                List<InventoryTraceEntry> trace = inventory.traceBatch(actor, entity.id(), snapshot.skuId(),
                        serial, 0, 100).entries();
                assertTrue(trace.stream().anyMatch(entry -> entry.movementId() == effect.inventoryMovementId()
                        && entry.line().serialCode().equals(serial)), serial);
                assertTrue(trace.stream().anyMatch(entry -> "RECEIPT".equals(entry.sourceType())),
                        serial + " has its posted opening receipt");
                var stockBalances = inventory.searchStock(actor, entity.id(), "DEMO-SKU-00003",
                        null, null, 0, 100).entries();
                assertTrue(stockBalances.stream().filter(balance -> serial.equals(balance.serialCode()))
                        .allMatch(balance -> balance.onHand().signum() == 0 && balance.reserved().signum() == 0
                                && balance.qualityHeld().signum() == 0 && balance.available().signum() == 0),
                        serial + " has no remaining on-hand, reserved or held stock");

                ReceivableInvoice invoice = invoices.stream()
                        .filter(candidate -> candidate.salesOrderId() != null
                                && candidate.salesOrderId() == order.id())
                        .findFirst().orElseThrow(() -> new AssertionError("Missing invoice for " + order.reference()));
                assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status(), invoice.reference());
                assertEquals(order.id(), invoice.salesOrderId());
                assertTrue(invoice.grossAmount().signum() > 0, invoice.reference());
                assertEquals(0, invoice.openBalance().signum(), invoice.reference());
                assertFalse(invoice.invoiceDate().isAfter(run.endDate()), invoice.reference());
                ReceivablePayment payment = payments.stream().filter(candidate -> candidate.allocations().stream()
                                .anyMatch(allocation -> allocation.invoiceId() == invoice.id()))
                        .findFirst().orElseThrow(() -> new AssertionError("Missing payment for " + invoice.reference()));
                assertEquals(0, invoice.grossAmount().compareTo(payment.allocatedAmount()), invoice.reference());
                assertEquals(0, payment.remainingAmount().signum(), payment.reference());
                assertEquals(1, payment.allocations().size(), payment.reference());
                assertEquals(invoice.id(), payment.allocations().getFirst().invoiceId());
                assertFalse(payment.paymentDate().isAfter(run.endDate()), payment.reference());
            }
            assertEquals(expectedCount, seenSerials.size(), company.entityCode());
            summaries.add(company.entityCode() + ": " + expectedCount + " delivered serial sales, paid invoices and "
                    + "installed assets; posted serial COGS " + totalCogs + " " + entity.currency());
        }
        return List.copyOf(summaries);
    }

    private static void assertJournalLine(JournalEntry journal, long accountId,
                                          BigDecimal debit, BigDecimal credit) {
        var lines = journal.lines().stream().filter(line -> line.accountId() == accountId).toList();
        assertEquals(1, lines.size(), journal.reference());
        assertEquals(0, debit.compareTo(lines.getFirst().debit()), journal.reference());
        assertEquals(0, credit.compareTo(lines.getFirst().credit()), journal.reference());
    }

    private record Company(String entityCode, String code, String priceBookCode, PricingChannel priceChannel) {}
}