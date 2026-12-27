// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;

import java.util.Arrays;
import java.util.List;

/** Explicit demo-data size. Small is the default. Loading is always an explicit action. */
public enum DemoProfile {
    /**
     * Test-only structural size: every kind of record and document sequence the parts create, a few dozen of each.
     * The service rejects it unless {@code kitchensink.demo.allow-tiny=true}; the page and the startup property never
     * offer it, so a packaged application cannot load it.
     */
    TINY(new DemoTargets(66, 30, 6, 6, 45, 9, 3, 4, 3, 3, 3), true, true),
    /** Daily use and class exercises. */
    SMALL(new DemoTargets(1_200, 800, 60, 30, 1_500, 300, 60, 100, 30, 50, 50), true, false),
    /** Demonstrations. */
    MEDIUM(new DemoTargets(4_000, 2_500, 200, 100, 7_500, 1_500, 300, 400, 100, 250, 250), true, false),
    /** Realistic volume. Configured now; unavailable until owner-approved full-size validation. */
    BIG(new DemoTargets(12_000, 8_000, 600, 300, 30_000, 6_000, 1_200, 2_000, 300, 1_000, 1_000), false, false),
    /** Performance exercises. Configured now; unavailable until owner-approved full-size validation. */
    HUGE(new DemoTargets(60_000, 40_000, 3_000, 1_500, 150_000, 30_000, 6_000, 10_000, 1_500, 5_000, 5_000), false, false);

    private final DemoTargets targets;
    private final boolean available;
    private final boolean testOnly;

    DemoProfile(DemoTargets targets, boolean available, boolean testOnly) {
        this.targets = targets;
        this.available = available;
        this.testOnly = testOnly;
    }

    /** @return whether this size exists for automated tests only and is never offered to operators */
    public boolean testOnly() {
        return testOnly;
    }

    /** @return approximate target counts over all three companies */
    public DemoTargets targets() {
        return targets;
    }

    /**
     * Returns this profile's Sales-order target for a demo company, preserving REQ-0002's 15/40/45 proportions.
     * @param companyIndex zero-based company index: 0 Manufacturing, 1 Wholesale, 2 Retail
     * @return the rounded target count for that company
     */
    public int salesOrdersForCompany(int companyIndex) {
        double proportion = switch (companyIndex) {
            case 0 -> 0.15;
            case 1 -> 0.40;
            case 2 -> 0.45;
            default -> throw new IllegalArgumentException("Demo company index must be 0, 1 or 2.");
        };
        return (int) Math.round(targets.salesOrders() * proportion);
    }

    /** @return whether this profile is available for ordinary loads in the current stage */
    public boolean available() {
        return available;
    }

    /**
     * Returns whether the availability gate accepts this profile, including an explicitly owner-authorized full-size
     * validation run. The separate test-only policy is still enforced by the service; this does not change
     * {@link #available()}.
     * @param ownerAuthorizedManualRun whether the process was explicitly enabled for a manual Big/Huge run
     * @return whether this profile passes the availability gate
     */
    public boolean availableForManualRun(boolean ownerAuthorizedManualRun) {
        return available || (ownerAuthorizedManualRun && (this == BIG || this == HUGE));
    }

    /**
     * Returns profiles that may be offered on the operator page. Tiny remains test-only and is never offered.
     * @param ownerAuthorizedManualRun whether the process was explicitly enabled for a manual Big/Huge run
     * @return the operator-selectable profiles
     */
    public static List<DemoProfile> operatorOptions(boolean ownerAuthorizedManualRun) {
        return Arrays.stream(values())
                .filter(profile -> !profile.testOnly && profile.availableForManualRun(ownerAuthorizedManualRun))
                .toList();
    }

    /** @return operator-facing label for this profile */
    public String displayName() {
        return switch (this) {
            case TINY -> "Tiny";
            case SMALL -> "Small (default)";
            case MEDIUM -> "Medium";
            case BIG -> "Big";
            case HUGE -> "Huge";
        };
    }
}
