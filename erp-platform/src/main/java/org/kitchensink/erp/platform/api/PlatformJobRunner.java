// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.kitchensink.erp.foundation.api.Actor;

/**
 * Executes standalone synchronous jobs with best-effort execution-failure history.
 * Calls must not run inside an existing transaction. If recording a failure
 * itself fails, that recording exception propagates instead of a
 * {@link JobExecutionException}; process termination or database unavailability
 * can prevent a history record.
 */
public interface PlatformJobRunner {
    /**
     * Runs a configuration snapshot in its own transaction.
     * @param actor local administrator
     * @param entityId owning entity
     * @throws IllegalStateException if a transaction is already active
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException if the actor is not an administrator
     * @throws JobExecutionException when execution fails and failure history is recorded
     */
    void runSnapshot(Actor actor, long entityId);

    /**
     * Runs a readiness check in its own transaction.
     * @param actor local administrator
     * @param entityId owning entity
     * @return whether the readiness check passed
     * @throws IllegalStateException if a transaction is already active
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException if the actor is not an administrator
     * @throws JobExecutionException when execution fails and failure history is recorded
     */
    boolean runReadiness(Actor actor, long entityId);
}
