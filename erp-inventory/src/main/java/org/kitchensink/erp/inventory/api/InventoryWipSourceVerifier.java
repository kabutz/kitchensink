// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import org.kitchensink.erp.foundation.api.Actor;

/**
 * Workflow-owned verifier port consumed by Inventory without a reverse module dependency.
 * Implementations return immutable evidence rather than Boolean authorization results.
 */
public interface InventoryWipSourceVerifier {
    /** Resolves authoritative Workflow provenance for a posted Inventory issue line.
     *
     * @param actor authorized Inventory administrator
     * @param entityId owning legal entity
     * @param issueMovementId posted issue movement
     * @param issueLineNumber one-based line within that movement
     * @return immutable classification and canonical link identifiers; never null
     */
    InventoryWipSourceResolution resolveWipSourceLink(Actor actor, long entityId,
                                                        long issueMovementId, int issueLineNumber);

    /** Authorizes one exact Workflow event payload against its linked Inventory source line.
     *
     * @param actor authorized Inventory administrator
     * @param entityId owning legal entity
     * @param workflowEventId Workflow event to authorize
     * @param issueMovementId posted issue movement
     * @param issueLineNumber one-based line within that movement
     * @param kind disposition kind
     * @param requestHash canonical hash of the requested payload
     * @return immutable classification and authorization evidence; never a Boolean or null
     */
    InventoryWipDispositionAuthorization authorizeWipDisposition(Actor actor, long entityId,
                                                                  long workflowEventId, long issueMovementId,
                                                                  int issueLineNumber, String kind,
                                                                  String requestHash);
}