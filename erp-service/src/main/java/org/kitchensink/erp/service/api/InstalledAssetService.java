// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped installed-asset persistence and non-posting warranty eligibility. */
public interface InstalledAssetService {
    /**
     * Registers one serial from a delivered shipment, deriving its buyer and SKU from source records.
     * Exact request-key retries return the immutable original; changed retries fail.
     * @param actor administrator registering the asset
     * @param entityId owning legal entity
     * @param request shipment serial and evidence-backed warranty terms
     * @return persisted asset and registration history
     * @throws IllegalArgumentException for invalid, unavailable or inconsistent source data, duplicates,
     *         or changed retries
     * @throws SecurityException when the actor is not an administrator
     */
    InstalledAsset registerFromDeliveredShipment(Actor actor, long entityId,
                                                 InstalledAssetRegistrationRequest request);

    /** Reads one persisted asset with immutable source and warranty snapshots.
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param assetId Service asset identifier
     * @return persisted asset and history
     * @throws IllegalArgumentException if no entity-owned asset has this identifier
     */
    InstalledAsset installedAsset(Actor actor, long entityId, long assetId);

    /** Searches by literal serial, SKU/customer name or source reference with bounded pagination.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal substring, at most 100 characters
     * @param page zero-based page, 0 through 1000
     * @param size page size, 1 through 100
     * @return ordered immutable result page
     * @throws IllegalArgumentException for invalid search text or page bounds
     */
    InstalledAssetPage searchInstalledAssets(Actor actor, long entityId, String text, int page, int size);

    /** Evaluates stored warranty terms for a ticket date and issue without creating a ticket or charge.
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param assetId registered Service asset
     * @param ticketOpenedOn date used for inclusive warranty eligibility
     * @param issueCode reported issue category
     * @return deterministic date/exclusion eligibility and source order/shipment references
     * @throws IllegalArgumentException if the asset or evaluation input is invalid
     */
    WarrantyCoverageResult evaluateWarranty(Actor actor, long entityId, long assetId,
                                            LocalDate ticketOpenedOn, String issueCode);
}