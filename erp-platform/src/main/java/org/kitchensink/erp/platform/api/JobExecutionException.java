// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.UUID;

/** Unexpected standalone job failure recorded under a diagnostic reference. */
public class JobExecutionException extends RuntimeException {
    private final UUID reference;

    /**
     * Creates an exception without including underlying exception details in its message.
     * @param reference diagnostic reference
     * @param cause original execution failure
     */
    public JobExecutionException(UUID reference, RuntimeException cause) {
        super("Job execution failed. Reference: " + reference, cause);
        this.reference = reference;
    }

    /**
     * Returns the reference shared by failure history and server log.
     * @return diagnostic reference
     */
    public UUID reference() {
        return reference;
    }
}
