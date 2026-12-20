// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;

import java.time.Duration;

/**
 * Persisted progress of the current load, readable while it runs.
 * @param state {@code NOT_STARTED}, {@code IN_PROGRESS}, {@code FAILED} or {@code COMPLETE}
 * @param currentPart title of the part loading now, the failed part, or the next pending part; empty when complete
 * @param partsCompleted number of committed parts
 * @param partCount number of parts in this load
 * @param itemsLoaded records created by the committed parts
 * @param fraction {@code partsCompleted / partCount}, 0.0 when there are no parts
 * @param failure message of the last failure, or empty
 * @param elapsed time since load start; in-progress reads use the controlled clock, terminal states use persisted update time
 */
public record DemoProgress(String state, String currentPart, int partsCompleted, int partCount,
                           long itemsLoaded, double fraction, String failure, Duration elapsed) {

    /** Retains the original constructor for callers that build progress values without timing data. */
    public DemoProgress(String state, String currentPart, int partsCompleted, int partCount,
                        long itemsLoaded, double fraction, String failure) {
        this(state, currentPart, partsCompleted, partCount, itemsLoaded, fraction, failure, Duration.ZERO);
    }
}
