// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped BOM revision persistence and non-mutating explosion preview. */
public interface BomRevisionService {
    /**
     * Creates an immutable effective-dated revision and appends its audit event atomically.
     * Exact request-key retries return the original revision; a changed replay fails.
     *
     * @param actor administrator creating the revision
     * @param entityId owning legal entity
     * @param request complete stable retry key and revision snapshot
     * @return persisted revision with its generated identifier
     * @throws IllegalArgumentException for invalid Catalog references, unit mismatch, duplicate or overlapping revisions
     * @throws SecurityException when the actor is not an administrator
     */
    BomRevision createRevision(Actor actor, long entityId, BomRevisionRequest request);

    /**
     * Reads one persisted revision without allowing access across legal entities.
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param revisionId persisted revision identifier
     * @return the revision snapshot
     * @throws IllegalArgumentException if the identifier is invalid or no entity-owned revision exists
     */
    BomRevision revision(Actor actor, long entityId, long revisionId);

    /**
     * Searches by optional parent and literal revision-code text with bounded pagination.
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param parentSkuId optional Catalog parent SKU filter
     * @param text optional literal revision-code substring
     * @param page zero-based page, from 0 through 1000
     * @param size page size, from 1 through 100
     * @return an immutable bounded page of revisions
     * @throws IllegalArgumentException if a filter or page bound is invalid
     */
    BomRevisionPage searchRevisions(Actor actor, long entityId, Long parentSkuId, String text, int page, int size);

    /**
     * Explodes the Catalog root SKU using this entity's persisted revision snapshots.
     * This preview never reserves or changes stock.
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param rootSkuId Catalog root SKU identifier
     * @param quantity positive required output in the root SKU base unit
     * @param requiredOn date used to select effective BOM revisions
     * @return deterministic path-level explosion and SKU-sorted totals
     * @throws IllegalArgumentException if the SKU, quantity, effective revisions, units or cycle is invalid
     */
    BomExplosion explode(Actor actor, long entityId, long rootSkuId, BigDecimal quantity, LocalDate requiredOn);
}
