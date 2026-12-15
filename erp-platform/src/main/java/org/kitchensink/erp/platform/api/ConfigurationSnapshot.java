// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.time.Instant;

/**
 * Completed, point-in-time entity configuration snapshot.
 * @param id run identifier
 * @param actorId administrator who requested the run
 * @param completedAt completion instant
 * @param openPeriods count of open fiscal periods
 * @param activeLocations count of active locations
 * @param inactiveLocations count of inactive locations
 * @param activeUnits count of active organizational units
 * @param inactiveUnits count of inactive organizational units
 */
public record ConfigurationSnapshot(long id, String actorId, Instant completedAt, long openPeriods,
                                    long activeLocations, long inactiveLocations,
                                    long activeUnits, long inactiveUnits) {
}
