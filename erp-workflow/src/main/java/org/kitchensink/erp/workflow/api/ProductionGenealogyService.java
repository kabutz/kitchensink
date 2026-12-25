// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.Instant;
import org.kitchensink.erp.foundation.api.Actor;

/** Reads actual entity-owned source-to-output production genealogy composed from public owner APIs.
 *
 * <p>Workflow links immutable Manufacturing allocations to its durable finished-output postings and Inventory
 * movement lines. The materialized page token survives later writes and process restart. Inventory and Manufacturing
 * retain their own read boundaries; the result does not claim one cross-module database snapshot.</p>
 */
public interface ProductionGenealogyService {
    /** Captures the bounded forward trace from one exact lot or serial identity.
     *
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param source exact Catalog SKU and tracking identity; BULK returns UNTRACEABLE
     * @param asOf inclusive recorded-evidence cutoff
     * @return durable cursor metadata, with COMPLETE and zero links only when the source was verified and no outputs
     *         were found
     * @throws IllegalArgumentException for an invalid identity, cutoff, or missing/foreign SKU
     * @throws IllegalStateException when source-owner evidence is inconsistent
     * @throws SecurityException when the actor cannot read the entity or a required source
     */
    ProductionGenealogySnapshot beginForwardTrace(Actor actor, long entityId, ProductionLotIdentity source,
                                                  Instant asOf);

    /** Reads one stable page from a previously materialized trace; access to the entity is rechecked on every page.
     *
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity bound to the token
     * @param snapshotToken opaque token returned by {@link #beginForwardTrace(Actor, long, ProductionLotIdentity,
     *        Instant)}
     * @param page zero-based page from 0 through 999
     * @param size page size from 1 through 100
     * @return immutable page in deterministic source-output order
     * @throws IllegalArgumentException for an invalid page or an unknown/foreign token
     * @throws SecurityException when the actor cannot read the entity
     */
    ProductionGenealogyPage tracePage(Actor actor, long entityId, String snapshotToken, int page, int size);
}