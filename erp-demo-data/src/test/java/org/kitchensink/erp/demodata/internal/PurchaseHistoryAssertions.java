// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrder;
import org.kitchensink.erp.procurement.api.PurchaseReceipt;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingResult;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;

import static org.junit.jupiter.api.Assertions.*;

/** Public-service assertions for purchase volume, lifecycle, stock coverage and modeled coverage ratios. */
final class PurchaseHistoryAssertions {
    /** Deterministic document evidence and the measured company-level stock and purchasing ratios. */
    record Evidence(List<String> documents, List<String> ratios) {
        /** Copies report values so two independently seeded databases can be compared. */
        Evidence {
            documents = List.copyOf(documents);
            ratios = List.copyOf(ratios);
        }
    }

    /** Utility class; instantiate no stateful assertion helpers. */
    private PurchaseHistoryAssertions() {}

    /** Asserts public Procurement and Inventory behavior and reports measured coverage for each demo company. */
    static Evidence assertHistory(Actor actor, DemoRun run, PlatformService platform, CatalogService catalog,
                                  InventoryService inventory, ProcurementService procurement,
                                  FulfillmentService fulfillment, ReceivablesService receivables,
                                  PayablesService payables, CustomerReturnPostingWorkflowService returnPosting,
                                  AccountingService accounting) {
        List<LegalEntity> entities = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().startsWith("DEMO-"))
                .sorted(Comparator.comparing(LegalEntity::code)).toList();
        assertEquals(3, entities.size());
        List<String> documents = new ArrayList<>();
        List<String> ratios = new ArrayList<>();
        List<String> ratioFailures = new ArrayList<>();
        for (int entityIndex = 0; entityIndex < entities.size(); entityIndex++) {
            LegalEntity entity = entities.get(entityIndex);
            List<PurchaseOrder> orders = purchaseOrders(actor, entity.id(), procurement).stream()
                    .filter(order -> !order.reference().startsWith("DEMO-PO-LATE-RTL-")).toList();
            List<PurchaseOrder> qualityOrders = orders.stream()
                    .filter(order -> order.reference().equals("DEMO-PO-QUALITY-MFG-001")).toList();
            List<PurchaseOrder> recipeSupplyOrders = orders.stream()
                    .filter(order -> order.reference().startsWith("DEMO-PO-REC-MFG-")).toList();
            assertEquals(entity.code().equals("DEMO-MFG") ? 1 : 0, recipeSupplyOrders.size(),
                    entity.code() + " has its separate recipe-supply purchase order");
            assertEquals(entity.code().equals("DEMO-MFG") ? 1 : 0, qualityOrders.size(),
                    entity.code() + " has its authorized inspection-source purchase order");
            List<PurchaseOrder> historyOrders = orders.stream()
                    .filter(order -> !order.reference().startsWith("DEMO-PO-APPROVAL-")
                            && !order.reference().equals("DEMO-PO-QUALITY-MFG-001")
                            && !order.reference().startsWith("DEMO-PO-REC-MFG-")).toList();
            Set<Long> seededPurchaseOrderIds = java.util.stream.Stream.concat(
                            java.util.stream.Stream.concat(historyOrders.stream()
                                    .filter(order -> order.reference().startsWith("DEMO-PO-HIST-")),
                                    qualityOrders.stream()), recipeSupplyOrders.stream())
                    .map(PurchaseOrder::id).collect(java.util.stream.Collectors.toSet());
            int historyTarget = DemoTargets.share(run.profile().targets().purchaseOrders(), entityIndex);
            assertEquals(historyTarget, historyOrders.size(), entity.code() + " purchase history order target");
            assertEquals(historyTarget + 2 + qualityOrders.size() + recipeSupplyOrders.size(), orders.size(),
                    entity.code() + " total orders including approvals and seeded extra purchases");
            assertTrue(orders.stream().anyMatch(order -> order.status().equals("ACKNOWLEDGED")),
                    entity.code() + " has an acknowledged order without a receipt");
            assertTrue(orders.stream().anyMatch(order -> order.status().equals("PARTIALLY_RECEIVED")),
                    entity.code() + " has a partly received order");
            assertTrue(orders.stream().allMatch(order -> !order.orderDate().isBefore(run.historyStartsOn())
                            && !order.orderDate().isAfter(run.endDate())),
                    entity.code() + " purchase dates are inside the history window");

            List<PurchaseReceipt> receipts = purchaseReceipts(actor, entity.id(), procurement);
            assertFalse(receipts.isEmpty(), entity.code() + " has a recorded supplier receipt");
            Set<String> receivedCategories = new HashSet<>();
            for (PurchaseReceipt receipt : receipts) {
                assertFalse(receipt.receivedOn().isAfter(run.endDate()), entity.code() + " receipt date");
                for (var line : receipt.lines()) {
                    receivedCategories.add(catalog.sku(actor, entity.id(), line.skuId()).categoryCode());
                }
            }
            if (!run.profile().testOnly()) {
                assertTrue(receivedCategories.size() >= 6,
                        entity.code() + " purchase receipts cover all six categories: " + receivedCategories);
            }
            BigDecimal purchaseReceiptValue = purchaseReceiptValue(actor, entity, receipts, seededPurchaseOrderIds,
                    procurement);
            BigDecimal invoicedReceiptValue = invoicedReceiptValue(actor, entity.id(), seededPurchaseOrderIds, payables);
            BigDecimal shipmentCogsValue = postedShipmentCogs(actor, entity.id(), run.endDate(), inventory);
            assertTrue(shipmentCogsValue.signum() > 0, entity.code() + " has posted shipment COGS");
            BigDecimal returnCogsValue = postedCustomerReturnCogs(actor, entity.id(), fulfillment, returnPosting);
            var valuation = inventory.valuation(actor, entity.id(), null);
            BigDecimal inTransitValue = inTransitValue(actor, entity.id(), inventory);
            assertTrue(inTransitValue.signum() > 0, entity.code() + " has owned stock in transit");
            BigDecimal ownedInventoryValue = valuation.totalValue().add(inTransitValue);
            assertReceiptLedger(actor, entity, run.endDate(), purchaseReceiptValue, invoicedReceiptValue,
                    shipmentCogsValue, returnCogsValue, ownedInventoryValue, accounting);
            Set<String> stockedCategories = new HashSet<>();
            valuation.rows().stream().filter(row -> row.quantity().signum() > 0)
                    .forEach(row -> stockedCategories.add(catalog.sku(actor, entity.id(), row.skuId()).categoryCode()));
            assertTrue(stockedCategories.size() >= 6,
                    entity.code() + " has physical stock in six categories: " + stockedCategories);

            BigDecimal costOfSales = modeledCostOfSales(actor, run, entity, receivables);
            BigDecimal openPurchaseValue = orders.stream().flatMap(order -> order.lines().stream())
                    .map(line -> line.outstandingQuantity().multiply(line.unitPrice()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal stockMonths = valuation.totalValue().multiply(BigDecimal.valueOf(12))
                    .divide(costOfSales, 4, RoundingMode.HALF_UP);
            BigDecimal openPurchaseWeeks = openPurchaseValue.multiply(BigDecimal.valueOf(52))
                    .divide(costOfSales, 4, RoundingMode.HALF_UP);
            if (!run.profile().testOnly()) {
                if (stockMonths.compareTo(new BigDecimal("2")) < 0
                        || stockMonths.compareTo(new BigDecimal("4")) > 0) {
                    ratioFailures.add(entity.code() + " stock coverage in months: " + stockMonths);
                }
                if (openPurchaseWeeks.compareTo(new BigDecimal("4")) < 0
                        || openPurchaseWeeks.compareTo(new BigDecimal("8")) > 0) {
                    ratioFailures.add(entity.code() + " open purchase coverage in weeks: " + openPurchaseWeeks);
                }
            }
            ratios.add(entity.code() + ": stock " + valuation.totalValue() + " / modeled 12-month cost of sales "
                    + costOfSales + " = " + stockMonths + " months; outstanding purchase orders "
                    + openPurchaseValue.setScale(2, RoundingMode.HALF_UP) + " = " + openPurchaseWeeks + " weeks; "
                    + stockedCategories.size() + " stocked categories and " + receivedCategories.size()
                    + " receipt categories.");
            documents.addAll(documentEvidence(entity, orders, receipts, valuation.rows()));
            documents.add("PURCHASE-LEDGER|" + entity.code() + "|" + purchaseReceiptValue);
            documents.add("INVENTORY-LEDGER|" + entity.code() + "|" + ownedInventoryValue);
            documents.add("RETURN-COGS-LEDGER|" + entity.code() + "|" + returnCogsValue);
        }
        assertTrue(ratioFailures.isEmpty(), String.join("\n", ratioFailures));
        return new Evidence(documents, ratios);
    }

    /** Reads all entity purchase orders through bounded public pages. */
    private static List<PurchaseOrder> purchaseOrders(Actor actor, long entityId, ProcurementService procurement) {
        List<PurchaseOrder> orders = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = procurement.searchPurchaseOrders(actor, entityId, "", "", page, 100);
            orders.addAll(result.entries());
            if (!result.hasNext()) return List.copyOf(orders);
        }
    }

    /** Reads all purchasing receipts through bounded public pages. */
    private static List<PurchaseReceipt> purchaseReceipts(Actor actor, long entityId,
                                                          ProcurementService procurement) {
        List<PurchaseReceipt> receipts = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = procurement.searchReceipts(actor, entityId, "", page, 100);
            receipts.addAll(result.entries());
            if (!result.hasNext()) return List.copyOf(receipts);
        }
    }

    /** Sums immutable receipt-time values for purchase-history orders through the public Procurement snapshot. */
    private static BigDecimal purchaseReceiptValue(Actor actor, LegalEntity entity, List<PurchaseReceipt> receipts,
                                                   Set<Long> purchaseOrderIds, ProcurementService procurement) {
        BigDecimal value = BigDecimal.ZERO.setScale(2);
        int matchedReceipts = 0;
        for (PurchaseReceipt receipt : receipts) {
            if (!purchaseOrderIds.contains(receipt.purchaseOrderId())) continue;
            var snapshot = procurement.receiptMatchingSnapshot(actor, entity.id(), receipt.id());
            assertEquals(entity.currency(), snapshot.currency(), entity.code() + " receipt functional currency");
            for (var line : snapshot.lines()) {
                assertNotNull(line.sourceExtension(), entity.code() + " receipt source amount");
                value = value.add(line.sourceExtension());
            }
            matchedReceipts++;
        }
        assertTrue(matchedReceipts > 0, entity.code() + " has a purchase-history receipt to post");
        return value;
    }

    /** Sums receipt-time source amounts already relieved by posted supplier invoices. */
    private static BigDecimal invoicedReceiptValue(Actor actor, long entityId, Set<Long> purchaseOrderIds,
                                                   PayablesService payables) {
        BigDecimal value = BigDecimal.ZERO.setScale(2);
        for (int page = 0; ; page++) {
            var result = payables.searchInvoices(actor, entityId, "", PayableInvoiceStatus.POSTED, page, 100);
            for (var invoice : result.entries()) {
                if (invoice.purchaseOrderId() == null || !purchaseOrderIds.contains(invoice.purchaseOrderId())) continue;
                for (var line : invoice.lines()) {
                    for (var allocation : line.receiptAllocations()) {
                        assertNotNull(allocation.functionalCurrencySourceAmount(),
                                "posted invoice allocation has receipt source value");
                        value = value.add(allocation.functionalCurrencySourceAmount());
                    }
                }
            }
            if (!result.hasNext()) return value;
        }
    }

    /** Sums posted shipment costs from the public Inventory movement history through an inclusive date. */
    private static BigDecimal postedShipmentCogs(Actor actor, long entityId, LocalDate asOf,
                                                InventoryService inventory) {
        BigDecimal value = BigDecimal.ZERO.setScale(2);
        for (int page = 0; ; page++) {
            var result = inventory.searchMovements(actor, entityId, "", page, 100);
            for (var movement : result.entries()) {
                if (!"RESERVATION".equals(movement.sourceType()) || movement.movementDate().isAfter(asOf)) continue;
                BigDecimal movementCost = movement.lines().stream().map(line -> line.extendedCost())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                value = value.add(movementCost);
            }
            if (!result.hasNext()) return value;
        }
    }

    /** Sums Workflow's public source-cost reversals for the demo customer-return receipts. */
    private static BigDecimal postedCustomerReturnCogs(Actor actor, long entityId, FulfillmentService fulfillment,
                                                       CustomerReturnPostingWorkflowService returnPosting) {
        BigDecimal value = BigDecimal.ZERO.setScale(2);
        for (int page = 0; ; page++) {
            var receipts = fulfillment.searchReturns(actor, entityId, "DEMO-RET-FUL-", "POSTED", page, 100);
            for (var receipt : receipts.entries()) {
                CustomerReturnPostingResult result = returnPosting.customerReturnPostingResult(
                        actor, entityId, receipt.id());
                if (result.returnCogsJournalId() != null) value = value.add(result.inventoryValueRestored());
            }
            if (!receipts.hasNext()) return value;
        }
    }

    /** Sums dispatched transfer-out movement values that remain owned in transit. */
    private static BigDecimal inTransitValue(Actor actor, long entityId, InventoryService inventory) {
        BigDecimal value = BigDecimal.ZERO;
        for (int page = 0; ; page++) {
            var transfers = inventory.searchTransfers(actor, entityId, "", "DISPATCHED", page, 100);
            for (var transfer : transfers.entries()) {
                var movements = inventory.searchMovements(actor, entityId, transfer.reference() + "-OUT", 0, 100);
                var matches = movements.entries().stream().filter(movement ->
                        "TRANSFER_OUT".equals(movement.sourceType())
                                && Long.toString(transfer.id()).equals(movement.sourceReference())).toList();
                assertFalse(movements.hasNext(), entityId + " transfer source movement fits one public page");
                assertEquals(1, matches.size(), entityId + " dispatched transfer has one source movement");
                var movement = matches.getFirst();
                assertEquals(transfer.reference() + "-OUT", movement.reference());
                assertEquals(transfer.transferDate(), movement.movementDate());
                assertEquals("POSTED", movement.status());
                value = value.add(movement.lines().stream().map(line -> line.extendedCost())
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
            }
            if (!transfers.hasNext()) return value;
        }
    }

    /** Reconciles posted stock value, receipt accruals, shipment COGS and the full trial balance.
     * @param actor administrator reading the entity's accounting data
     * @param entity demo legal entity
     * @param asOf inclusive accounting date
     * @param purchaseReceiptValue posted purchase-receipt source value
     * @param invoicedReceiptValue receipt value relieved by posted supplier invoices
     * @param shipmentCogsValue posted shipment COGS from public Inventory movement snapshots
     * @param returnCogsValue posted customer-return COGS reversals from public Workflow results
     * @param ownedInventoryValue on-hand FIFO value plus dispatched in-transit movement value
     * @param accounting public source of mapped accounts and the trial balance
     */
    private static void assertReceiptLedger(Actor actor, LegalEntity entity, LocalDate asOf,
                                            BigDecimal purchaseReceiptValue, BigDecimal invoicedReceiptValue,
                                            BigDecimal shipmentCogsValue, BigDecimal returnCogsValue,
                                            BigDecimal ownedInventoryValue,
                                            AccountingService accounting) {
        long inventoryId = accounting.requireMappedAccount(actor, entity.id(), AccountRole.INVENTORY).id();
        long cogsId = accounting.requireMappedAccount(actor, entity.id(), AccountRole.COGS).id();
        long accrualId = accounting.requireMappedAccount(actor, entity.id(), AccountRole.RECEIPT_ACCRUAL).id();
        var trialBalance = accounting.trialBalance(actor, entity.id(), asOf);
        var inventory = trialBalance.stream().filter(row -> row.accountId() == inventoryId).findFirst()
                .orElseThrow(() -> new AssertionError(entity.code() + " Inventory account is in the trial balance"));
        var cogs = trialBalance.stream().filter(row -> row.accountId() == cogsId).findFirst()
                .orElseThrow(() -> new AssertionError(entity.code() + " COGS account is in the trial balance"));
        var accrual = trialBalance.stream().filter(row -> row.accountId() == accrualId).findFirst()
                .orElseThrow(() -> new AssertionError(entity.code() + " receipt-accrual account is in the trial balance"));
        BigDecimal postedCogsBalance = cogs.debitBalance().subtract(cogs.creditBalance());
        assertEquals(0, postedCogsBalance.compareTo(shipmentCogsValue.subtract(returnCogsValue)), entity.code()
                + " shipment COGS less public return reversals reconcile to the COGS account");
        BigDecimal ledgerInventoryValue = inventory.debitBalance().subtract(inventory.creditBalance());
        assertEquals(0, ledgerInventoryValue.compareTo(ownedInventoryValue), entity.code()
                + " on-hand plus in-transit Inventory value reconciles to the net Inventory account balance");
        BigDecimal outstandingReceiptAccrual = purchaseReceiptValue.subtract(invoicedReceiptValue);
        assertEquals(0, accrual.creditBalance().subtract(accrual.debitBalance()).compareTo(outstandingReceiptAccrual),
                entity.code() + " uninvoiced purchase receipts reconcile to receipt-accrual credit balance");
        BigDecimal debits = trialBalance.stream().map(row -> row.debitTotal())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = trialBalance.stream().map(row -> row.creditTotal())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debits.compareTo(credits), entity.code() + " trial balance after purchase receipts");
    }

    /** Estimates modeled cost of sales from posted sales invoices and the seeded product-cost rates. */
    private static BigDecimal modeledCostOfSales(Actor actor, DemoRun run, LegalEntity entity,
                                                  ReceivablesService receivables) {
        LocalDate firstDay = run.endDate().minusMonths(12).plusDays(1);
        BigDecimal netSales = BigDecimal.ZERO;
        for (int page = 0; ; page++) {
            var result = receivables.searchInvoices(actor, entity.id(), null, null, page, 100);
            for (ReceivableInvoice invoice : result.entries()) {
                if (invoice.sourceType() == ReceivableInvoiceSourceType.SALES
                        && !invoice.invoiceDate().isBefore(firstDay) && !invoice.invoiceDate().isAfter(run.endDate())) {
                    netSales = netSales.add(invoice.netAmount());
                }
            }
            if (!result.hasNext()) break;
        }
        BigDecimal rate = entity.code().equals("DEMO-RETAIL")
                ? DemoProfileFinancialPlan.retailCostRate(run.profile()) : new BigDecimal("0.65");
        BigDecimal cost = netSales.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        assertTrue(cost.signum() > 0, entity.code() + " has modeled cost of sales");
        return cost;
    }

    /** Captures stable order, receipt and current valuation values for fresh-database determinism checks. */
    private static List<String> documentEvidence(LegalEntity entity, List<PurchaseOrder> orders,
                                                 List<PurchaseReceipt> receipts,
                                                 List<org.kitchensink.erp.inventory.api.InventoryValuationRow> stock) {
        List<String> evidence = new ArrayList<>();
        orders.stream().sorted(Comparator.comparing(PurchaseOrder::reference)).forEach(order -> {
            String lines = order.lines().stream().map(line -> line.skuCode() + ":"
                    + decimal(line.orderedQuantity()) + ":" + decimal(line.receivedQuantity()) + ":"
                    + decimal(line.unitPrice())).collect(java.util.stream.Collectors.joining(","));
            evidence.add("ORDER|" + entity.code() + "|" + order.reference() + "|" + order.status() + "|"
                    + order.orderDate() + "|" + lines);
        });
        receipts.stream().sorted(Comparator.comparing(PurchaseReceipt::reference)).forEach(receipt -> {
            String lines = receipt.lines().stream().map(line -> line.skuCode() + ":" + decimal(line.quantity()))
                    .collect(java.util.stream.Collectors.joining(","));
            evidence.add("RECEIPT|" + entity.code() + "|" + receipt.reference() + "|" + receipt.sourceKey() + "|"
                    + receipt.receivedOn() + "|" + receipt.status() + "|" + lines);
        });
        stock.stream().sorted(Comparator.comparing(row -> row.sku() + row.warehouseCode() + row.binCode()))
                .forEach(row -> evidence.add("STOCK|" + entity.code() + "|" + row.sku() + "|"
                        + decimal(row.quantity()) + "|" + decimal(row.value())));
        return List.copyOf(evidence);
    }

    /** Formats a decimal without locale-sensitive output for deterministic evidence. */
    private static String decimal(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}