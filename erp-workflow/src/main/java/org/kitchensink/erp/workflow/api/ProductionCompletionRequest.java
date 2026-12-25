// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.Objects;

/** Stable entity-local request identity for one terminal production close.
 *
 * @param requestKey caller-supplied idempotency key
 */
public record ProductionCompletionRequest(String requestKey) {
    /** Requires a request key; Workflow trims and canonicalizes its case before persistence. */
    public ProductionCompletionRequest {
        Objects.requireNonNull(requestKey, "requestKey");
    }
}