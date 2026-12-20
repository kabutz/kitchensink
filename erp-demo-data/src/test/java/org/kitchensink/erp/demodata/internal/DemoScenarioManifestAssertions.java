// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.util.List;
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
                                + "no timesheets or payroll runs are recorded.",
                        "/workforce"),
                new ExpectedScenario("Serial genealogy", "Two available serials DEMO-SERIAL-001/002.",
                        "/inventory/serials\\?text=DEMO-SERIAL"),
                new ExpectedScenario("Dated lot selection", "DEMO-LOT-001 expires 90 days after the fixed reference date.",
                        "/inventory/lots\\?text=DEMO-LOT"),
                new ExpectedScenario("Partial FIFO consumption",
                        "Seal kit: 17 remaining at 14 each, value 238.00; physical only.",
                        "/inventory/movements\\?text=DEMO-PARTIAL-FIFO"),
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
                        "Assembly SKUs exist; no fabricated BOM or production order.", "/catalog/sku/[1-9][0-9]*"),
                new ExpectedScenario("Serial product master",
                        "Serial policy is explicit on SKU 3, independent of physical serial history.",
                        "/catalog/sku/[1-9][0-9]*"),
                new ExpectedScenario("Physical FIFO valuation",
                        "The master-data part leaves 579.00 on hand and 52.00 in transit; later sales and purchase-history receipts add "
                                + "separate stock. No journal reconciliation claim.",
                        "/inventory/valuation"),
                new ExpectedScenario("Opening receipt audit",
                        "Twenty historical receipts remain immutable, each with a real source document.",
                        "/inventory/movements\\?text=DEMO-OPEN"),
                new ExpectedScenario("Fictional showroom locations",
                        "Two platform locations represent this entity's showrooms.", "/locations/search"),
                new ExpectedScenario("Regional warehouse arrival",
                        "Branch has four in-transit units awaiting the real transfer receipt action.", "/inventory"),
                new ExpectedScenario("Unstocked online product",
                        "Published SKU 21 has a reorder shortage; catalog publication does not invent availability.",
                        "/catalog/sku/[1-9][0-9]*"));

        assertEquals(expected.size(), run.scenarios().size());
        long scenarioEntity = run.scenarios().getFirst().entityId();
        assertTrue(scenarioEntity > 0);
        for (int index = 0; index < expected.size(); index++) {
            ExpectedScenario expectation = expected.get(index);
            DemoScenario actual = run.scenarios().get(index);
            assertEquals(index + 1, actual.number());
            assertEquals(scenarioEntity, actual.entityId());
            assertEquals(expectation.title(), actual.title());
            assertEquals(expectation.expected(), actual.expected());
            assertTrue(actual.path().matches(expectation.pathPattern()),
                    () -> "Unexpected destination for scenario " + actual.number() + ": " + actual.path());
        }
        assertEquals(1L, run.scenarios().stream().map(DemoScenario::entityId).distinct().count());
        assertThrows(UnsupportedOperationException.class, () -> run.scenarios().clear());
    }

    /** Expected public scenario title, state text, and destination pattern. */
    private record ExpectedScenario(String title, String expected, String pathPattern) {}
}