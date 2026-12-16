// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/**
 * Read-only comparison of two stored configuration snapshots. Every delta is newer minus older.
 *
 * @param olderSnapshot earlier input snapshot, or the same snapshot when IDs are equal
 * @param newerSnapshot later input snapshot, or the same snapshot when IDs are equal
 * @param openPeriodsDelta signed change in open fiscal-period count
 * @param activeLocationsDelta signed change in active-location count
 * @param inactiveLocationsDelta signed change in inactive-location count
 * @param activeUnitsDelta signed change in active-unit count
 * @param inactiveUnitsDelta signed change in inactive-unit count
 */
public record ConfigurationSnapshotComparison(ConfigurationSnapshot olderSnapshot,
                                              ConfigurationSnapshot newerSnapshot,
                                              long openPeriodsDelta,
                                              long activeLocationsDelta,
                                              long inactiveLocationsDelta,
                                              long activeUnitsDelta,
                                              long inactiveUnitsDelta) {
}