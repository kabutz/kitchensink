// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.time.Instant;

/**
 * Historical configuration readiness check; failure means one or both counts were zero.
 * @param id run identifier
 * @param actorId administrator who requested the run
 * @param completedAt completion instant
 * @param openPeriods count of open fiscal periods
 * @param activeLocations count of active locations
 * @param passed whether both counts were positive
 */
public record ConfigurationReadiness(long id, String actorId, Instant completedAt,
                                     long openPeriods, long activeLocations, boolean passed) {
}
