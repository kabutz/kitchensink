// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;

/** Explicit demo-data size. Small is the default. Loading is always an explicit action. */
public enum DemoProfile {
    /** Daily use and class exercises. */
    SMALL(new DemoTargets(1_200, 800, 60, 30, 1_500, 300, 60, 100, 30, 50, 50), true),
    /** Demonstrations. */
    MEDIUM(new DemoTargets(4_000, 2_500, 200, 100, 7_500, 1_500, 300, 400, 100, 250, 250), true),
    /** Realistic volume. Configured now; not loadable until its content packages exist. */
    BIG(new DemoTargets(12_000, 8_000, 600, 300, 30_000, 6_000, 1_200, 2_000, 300, 1_000, 1_000), false),
    /** Performance exercises. Configured now; not loadable until its content packages exist. */
    HUGE(new DemoTargets(60_000, 40_000, 3_000, 1_500, 150_000, 30_000, 6_000, 10_000, 1_500, 5_000, 5_000), false);

    private final DemoTargets targets;
    private final boolean available;

    DemoProfile(DemoTargets targets, boolean available) {
        this.targets = targets;
        this.available = available;
    }

    /** @return approximate target counts over all three companies */
    public DemoTargets targets() {
        return targets;
    }

    /** @return whether this size can be loaded in the current stage */
    public boolean available() {
        return available;
    }
}
