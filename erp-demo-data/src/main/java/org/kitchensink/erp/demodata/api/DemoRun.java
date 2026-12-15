// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;
import java.time.LocalDate;
import java.util.List;
/** Immutable completed seed manifest; counts are records created, not current live balances. */
public record DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                      int entities, int skus, int customers, int suppliers, int warehouses,
                      int storeLocations, int movements, int purchaseOrders, List<DemoScenario> scenarios) {
    /** Defensively captures the scenario list. */
    public DemoRun { scenarios = List.copyOf(scenarios); }
}
