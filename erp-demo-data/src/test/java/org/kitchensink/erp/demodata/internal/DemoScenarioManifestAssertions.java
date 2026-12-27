// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoScenario;
import static org.junit.jupiter.api.Assertions.*;

/** Assertions for the immutable, discoverable scenario manifest returned by the public seed API. */
final class DemoScenarioManifestAssertions {
    private DemoScenarioManifestAssertions() {}

    /** Verifies all scenario links, exact expected-state descriptions, and profile-dependent employee counts. */
    static void assertManifest(DemoRun run, int employeeCount) {
        List<ExpectedScenario> expected = List.of(
                new ExpectedScenario("Reserved sink demand", "20 on hand, 5 reserved, 15 available; no journal.",
                        "/inventory/reservations/[1-9][0-9]*"),
                new ExpectedScenario("Branch goods in transit",
                        "Four valve cartridges dispatched; destination not on hand.",
                        "/inventory/transfers/[1-9][0-9]*"),
                new ExpectedScenario("Open cycle count", "Opening stock snapshot captured; count is not posted.",
                        "/inventory/counts/[1-9][0-9]*"),
                new ExpectedScenario("Partial supplier delivery",
                        "10 ordered, 4 received, 6 outstanding; purchasing only, no stock/journal coupling.",
                        "/procurement/orders/[1-9][0-9]*"),
                new ExpectedScenario("Customer quotation draft",
                        "DEMO-QUOTE-001 is a DRAFT for two sinks; gross 453.60 in this entity currency. "
                                + "No order, reservation, or posting.",
                        "/quotations/[1-9][0-9]*"),
                new ExpectedScenario("Customer quotation awaiting review",
                        "DEMO-QUOTE-REVIEW-001 is SUBMITTED for administrator review; "
                                + "no order, reservation, or posting.",
                        "/quotations/[1-9][0-9]*"),
                new ExpectedScenario("Customer sales-order draft",
                        "DEMO-SO-001 is a priced one-sink DRAFT; it is not submitted, reserved, fulfilled, "
                                + "invoiced, or posted.",
                        "/sales/orders/[1-9][0-9]*"),
                new ExpectedScenario("Sales order awaiting credit review",
                        "DEMO-SO-CREDIT-001 is ON_HOLD because CRM credit is UNASSESSED; "
                                + "it has no reservation or posting.",
                        "/sales/orders/[1-9][0-9]*"),
                new ExpectedScenario("Customer showroom planning project",
                        "DEMO-PROJECT-001 is ACTIVE with two PLANNED tasks and a 1,500.00 "
                                + "functional-currency budget ceiling; no work, billing, cost, invoice, "
                                + "or journal is recorded.",
                        "/projects/[1-9][0-9]*"),
                new ExpectedScenario("Fictional employee directory",
                        employeeCount + " active fictional employees belong to DEMO-TEAM-OPERATIONS; "
                                + "project time and production payroll are recorded separately.",
                        "/workforce"),
                new ExpectedScenario("Serial genealogy", "Two available serials DEMO-SERIAL-001/002.",
                        "/inventory/serials\\?text=DEMO-SERIAL"),
                new ExpectedScenario("Dated lot selection", "DEMO-LOT-001 expires 90 days after the fixed reference date.",
                        "/inventory/lots\\?text=DEMO-LOT"),
                new ExpectedScenario("Never-stocked reorder shortage", "SKU 21 has zero on hand against threshold 10.",
                        "/inventory\\?text=DEMO-SKU-00021"),
                new ExpectedScenario("Online kitchen shop",
                        "Active B2C catalog and retail quotes; curated web orders are recorded through Sales while checkout simulations remain pending Workflow.",
                        "/storefront"),
                new ExpectedScenario("Trade and showroom price comparison",
                        "Two active price books; illustrative 20% tax, no accounting entries.", "/pricing"),
                new ExpectedScenario("Fictional customer contacts",
                        "Customer organizations have shipping addresses and example.invalid buyer emails.",
                        "/crm/accounts\\?text=DEMO-CUST"),
                new ExpectedScenario("Supplier sourcing catalog",
                        "First supplier offers sink SKU 1 at 40 each with a seven-day lead time.", "/procurement"),
                new ExpectedScenario("Spare parts master",
                        "Replacement parts are categorized independently from manufactured assemblies.",
                        "/catalog\\?text=DEMO-SKU-00001"),
                new ExpectedScenario("Manufactured assembly master",
                        "Assembly SKUs exist; a separate sink SKU has an effective BOM and routing for date-bounded production.",
                        "/catalog/sku/[1-9][0-9]*"),
                new ExpectedScenario("DEMO-MFG accepted production output",
                        "DEMO-MFG-PROD-000001 has a date-bounded output report and a real finished-goods receipt.",
                        "/manufacturing/work-orders/[1-9][0-9]*"),
                new ExpectedScenario("Serial product master",
                        "Serial policy is explicit on SKU 3, independent of physical serial history.",
                        "/catalog/sku/[1-9][0-9]*"),
                new ExpectedScenario("Physical FIFO valuation",
                        "Opening stock is posted to Inventory; four dispatched valve cartridges remain owned in transit. "
                                + "Sales, purchase history and the MFG recipe-supply receipt add separately valued stock.",
                        "/inventory/valuation"),
                new ExpectedScenario("Opening receipt audit",
                        "Twenty immutable opening receipts each have a separate date-matched Inventory balance.",
                        "/inventory/movements\\?text=DEMO-OPEN"),
                new ExpectedScenario("Fictional showroom locations",
                        "Two platform locations represent this entity's showrooms.", "/locations/search"),
                new ExpectedScenario("Regional warehouse arrival",
                        "Branch has four in-transit units awaiting the real transfer receipt action.", "/inventory"),
                new ExpectedScenario("Unstocked online product",
                        "Published SKU 21 has a reorder shortage; catalog publication does not invent availability.",
                        "/catalog/sku/[1-9][0-9]*"),
                new ExpectedScenario("A customer who returns goods unusually often",
                        "<named customer> has <count> posted return credits; "
                                + "other Retail customers each have at most one.",
                        "/sales/returns/[1-9][0-9]*"),
                new ExpectedScenario("Recent customer return awaiting inspection",
                        "The latest available Retail shipment has an approved return in Fulfillment quarantine; "
                        + "it has no stock disposition, credit or cash refund.",
                        "/fulfillment/returns/[1-9][0-9]*"),
                new ExpectedScenario("A supplier whose deliveries are getting later",
                        "DEMO-S-2 uses a 14-day catalog lead time; its three dated receipts arrived 1, 8 and 15 days "
                                + "after the corresponding order-date-plus-lead-time promise.",
                        "/procurement/orders/[1-9][0-9]*"),
                new ExpectedScenario("A product that repeatedly runs out",
                        "Available stock returned to zero after each of three replenishment/fulfillment cycles; it is "
                                + "now at zero against reorder point 2 with open Sales order DEMO-OUT-RTL-BACKLOG.",
                        "/inventory\\?text=DEMO-SKU-[0-9]{5}"),
                new ExpectedScenario("A failed inspection and its consequences",
                        "A received purchase line failed sampling; the entire line is on Inventory quality hold and "
                                + "its linked nonconformance remains ACTION_REQUIRED when loading completes.",
                        "/inventory\\?text=DEMO-SKU-[0-9]{5}"),
                new ExpectedScenario("A large customer who has stopped paying",
                        "<named customer> paid two earlier invoices; four later invoices are fully open in the "
                        + "1–30, 31–60, 61–90, 90+ day aging buckets. Its last payment predates the past year "
                        + "and CRM credit is ON_HOLD.",
                        "/receivables/invoices/[1-9][0-9]*"),
                new ExpectedScenario("Manufacturing serial sales and installed assets",
                        "Delivered serial-tracked orders are invoiced and paid; every shipped serial has a registered "
                                + "installed-asset warranty record.",
                        "/service/assets/[1-9][0-9]*"),
                new ExpectedScenario("Wholesale serial sales and installed assets",
                        "Delivered serial-tracked orders are invoiced and paid; every shipped serial has a registered "
                                + "installed-asset warranty record.",
                        "/service/assets/[1-9][0-9]*"),
                new ExpectedScenario("Retail serial sales and installed assets",
                        "Delivered serial-tracked orders are invoiced and paid; every shipped serial has a registered "
                                + "installed-asset warranty record.",
                        "/service/assets/[1-9][0-9]*"),
                new ExpectedScenario("Manufacturing open service ticket",
                        "A delivered serial asset has a date-bounded OPEN diagnostic ticket.",
                        "/service/tickets/[1-9][0-9]*"),
                new ExpectedScenario("Wholesale service work in progress",
                        "A delivered serial asset has a date-bounded IN_PROGRESS repair.",
                        "/service/tickets/[1-9][0-9]*"),
                new ExpectedScenario("Retail service repair waiting for parts",
                        "A delivered serial asset is WAITING_FOR_PARTS; Service has reserved no stock.",
                        "/service/tickets/[1-9][0-9]*"),
                new ExpectedScenario("Manufacturing completed service ticket",
                        "A date-bounded no-parts diagnostic is COMPLETED_NO_PARTS with no invoice or ledger posting.",
                        "/service/tickets/[1-9][0-9]*"),
                new ExpectedScenario("A project running over budget",
                        "<approved Workforce time cost> exceeds the reduced Manufacturing project budget.",
                        "/projects/[1-9][0-9]*"));

        boolean tinyProfile = run.profile().testOnly();
        if (tinyProfile) {
            expected = expected.stream()
                    .filter(row -> !row.title().equals("A large customer who has stopped paying")).toList();
        }
        assertEquals(expected.size(), run.scenarios().size());
        Map<String, DemoScenario> actualByTitle = new HashMap<>();
        for (DemoScenario scenario : run.scenarios()) {
            assertNull(actualByTitle.put(scenario.title(), scenario), "scenario titles remain unique");
        }
        Set<String> expectedTitles = expected.stream().map(ExpectedScenario::title)
                .collect(java.util.stream.Collectors.toSet());
        assertEquals(expectedTitles, actualByTitle.keySet());
        long manufacturingEntity = actualByTitle.get("Manufactured assembly master").entityId();
        long wholesaleEntity = actualByTitle.get("Wholesale serial sales and installed assets").entityId();
        long retailEntity = actualByTitle.get("Retail serial sales and installed assets").entityId();
        assertTrue(manufacturingEntity > 0 && retailEntity > 0 && wholesaleEntity > 0
                && manufacturingEntity != retailEntity && manufacturingEntity != wholesaleEntity
                && retailEntity != wholesaleEntity);
        for (int index = 0; index < run.scenarios().size(); index++) {
            assertEquals(index + 1, run.scenarios().get(index).number(), "scenario numbers remain contiguous");
        }
        for (int index = 0; index < expected.size(); index++) {
            ExpectedScenario expectation = expected.get(index);
            DemoScenario actual = actualByTitle.get(expectation.title());
            long expectedEntityId = expectedEntity(expectation.title(), manufacturingEntity, wholesaleEntity,
                    retailEntity);
            assertEquals(expectedEntityId, actual.entityId());
            assertEquals(expectation.title(), actual.title());
            if (expectation.expected().startsWith("<named customer>")) {
                if (actual.title().equals("A customer who returns goods unusually often")) {
                    assertTrue(actual.expected().matches(
                            ".+ has [0-9]+ posted return credits; other Retail customers each have at most one."));
                } else {
                    assertTrue(actual.expected().matches(".+ paid two earlier invoices; four later invoices are fully "
                            + "open in the 1–30, 31–60, 61–90, 90\\+ day aging buckets\\. Its last payment predates "
                            + "the past year and CRM credit is ON_HOLD\\."));
                }
            } else if (expectation.title().equals("A project running over budget")) {
                assertTrue(actual.expected().matches("Approved Workforce time cost of [0-9]+\\.[0-9]{2} EUR "
                        + "exceeds the current 700\\.00 EUR budget after an approved 1,800\\.00 EUR reduction "
                        + "from the 2,500\\.00 EUR baseline\\. No invoice or ledger posting\\."));
            } else {
                assertEquals(expectation.expected(), actual.expected());
            }
            assertTrue(actual.path().matches(expectation.pathPattern()),
                    () -> "Unexpected destination for scenario " + actual.number() + ": " + actual.path());
        }
        assertEquals(3L, run.scenarios().stream().map(DemoScenario::entityId).distinct().count());
        assertThrows(UnsupportedOperationException.class, () -> run.scenarios().clear());
    }

    private static long expectedEntity(String title, long manufacturingEntity, long wholesaleEntity,
                                       long retailEntity) {
        if (title.startsWith("Wholesale ") || title.equals("A large customer who has stopped paying")) {
            return wholesaleEntity;
        }
        if (title.startsWith("Retail ") || Set.of("A customer who returns goods unusually often",
                "Recent customer return awaiting inspection", "A supplier whose deliveries are getting later",
                "A product that repeatedly runs out").contains(title)) {
            return retailEntity;
        }
        return manufacturingEntity;
    }

    /** Expected public scenario title, state text, and destination pattern. */
    private record ExpectedScenario(String title, String expected, String pathPattern) {}
}