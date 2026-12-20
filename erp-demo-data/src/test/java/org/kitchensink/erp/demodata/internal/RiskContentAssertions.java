// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.risk.api.RiskItemStatus;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies Risk, Payables, Procurement and Sales demo records through their public read contracts. */
final class RiskContentAssertions {
    private RiskContentAssertions() {}

    /** Checks required records, pending states, side effects and deterministic business evidence per company. */
    static List<String> assertContent(Actor actor, DemoRun run, PlatformService platform, RiskService risk,
                                      PayablesService payables, ProcurementService procurement, SalesService sales) {
        List<String> evidence = new ArrayList<>();
        List<LegalEntity> entities = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().startsWith("DEMO-"))
                .sorted(Comparator.comparing(LegalEntity::code)).toList();
        assertEquals(3, entities.size());
        for (LegalEntity entity : entities) {
            var risks = risk.searchRiskItems(actor, entity.id(), "DEMO-RISK-", null, 0, 100).entries();
            assertEquals(2, risks.size(), entity.code() + " open risk items");
            assertEquals(Set.of(RiskItemStatus.SUBMITTED, RiskItemStatus.ACCEPTED),
                    risks.stream().map(item -> item.status()).collect(java.util.stream.Collectors.toSet()),
                    entity.code() + " risk lifecycle states");

            var incidents = risk.searchIncidents(actor, entity.id(), "DEMO-RISK-INC-", "OPEN", 0, 100).entries();
            assertEquals(2, incidents.size(), entity.code() + " open incidents");
            assertEquals(Set.of(2, 4), incidents.stream().map(incident -> incident.severity())
                    .collect(java.util.stream.Collectors.toSet()), entity.code() + " incident severities");
            assertTrue(incidents.stream().allMatch(incident -> incident.status().equals("OPEN")
                            && !incident.occurredOn().isAfter(run.endDate())),
                    entity.code() + " incident state and date");

            var invoices = payables.searchInvoices(actor, entity.id(), "DEMO-AP-APPROVAL-", null, 0, 100).entries();
            assertEquals(2, invoices.size(), entity.code() + " pending supplier invoices");
            assertTrue(invoices.stream().allMatch(invoice -> invoice.status() == PayableInvoiceStatus.PENDING_APPROVAL
                            && invoice.journalId() == null && !invoice.invoiceDate().isAfter(run.endDate())),
                    entity.code() + " supplier invoices remain unposted and pending");

            var purchaseOrders = procurement.searchPurchaseOrders(actor, entity.id(), "DEMO-PO-APPROVAL-",
                    "SUBMITTED", 0, 100).entries();
            assertEquals(2, purchaseOrders.size(), entity.code() + " pending purchase orders");
            assertTrue(purchaseOrders.stream().allMatch(order -> order.status().equals("SUBMITTED")
                            && !order.orderDate().isAfter(run.endDate())),
                    entity.code() + " purchase order lifecycle and date");

            var creditHeldOrders = sales.holdQueue(actor, entity.id(), "DEMO-SO-APPROVAL-", 0, 100).entries();
            assertEquals(1, creditHeldOrders.size(), entity.code() + " credit-held sales order");
            var heldOrder = creditHeldOrders.getFirst();
            assertEquals(SalesOrderStatus.ON_HOLD, heldOrder.status());
            assertTrue(!heldOrder.orderDate().isAfter(run.endDate()));
            assertTrue(sales.reservations(actor, entity.id(), heldOrder.id()).isEmpty(),
                    entity.code() + " held order has no stock reservation");

            assertEquals(5, invoices.size() + purchaseOrders.size() + creditHeldOrders.size(),
                    entity.code() + " approval items across three business kinds");
            evidence.add(entity.code() + " | risks=" + risks.stream().map(item -> item.title() + ":" + item.status())
                    .sorted().toList() + " | incidents=" + incidents.stream()
                    .map(incident -> incident.title() + ":" + incident.severity() + ":" + incident.occurredOn())
                    .sorted().toList() + " | invoices=" + invoices.stream()
                    .map(invoice -> invoice.reference() + ":" + invoice.status() + ":" + invoice.grossAmount())
                    .sorted().toList() + " | purchaseOrders=" + purchaseOrders.stream()
                    .map(order -> order.reference() + ":" + order.status() + ":" + order.total()).sorted().toList()
                    + " | sales=" + heldOrder.reference() + ":" + heldOrder.status() + ":" + heldOrder.creditStatus());
        }
        return List.copyOf(evidence);
    }
}