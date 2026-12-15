// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.time.Instant;
import java.util.UUID;

/**
 * An unexpected execution failure recorded by a standalone monitored job.
 * @param id failure identifier
 * @param actorId administrator who requested the job
 * @param jobType failed job
 * @param failedAt failure recording time
 * @param reference diagnostic reference, or null for a failure recorded before V01025
 */
public record JobExecutionFailure(long id, String actorId, PlatformJobType jobType, Instant failedAt, UUID reference) {
}
