// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import org.kitchensink.erp.inventory.api.InventoryMovement;

/** Immutable Service-to-Inventory link for one completed ticket parts issue.
 *
 * @param id Service-owned consumption identifier
 * @param entityId owning legal entity
 * @param ticketId Service ticket that requested the parts
 * @param requestKey canonical Service idempotency key
 * @param inventoryReference Inventory issue reference
 * @param inventoryMovementId Inventory-owned physical issue identifier
 * @param binId source bin
 * @param consumedOn Inventory movement date
 * @param description issue explanation
 * @param recordedBy local actor identifier
 * @param recordedAt Service link creation instant
 * @param inventoryMovement immutable movement and FIFO-cost snapshots from Inventory
 */
public record ServicePartConsumption(long id, long entityId, long ticketId, String requestKey,
                                     String inventoryReference, long inventoryMovementId, long binId,
                                     LocalDate consumedOn, String description, String recordedBy,
                                     Instant recordedAt, InventoryMovement inventoryMovement) {
    /** Validates the Service link against its Inventory-owned movement.
     *
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if identity, reference or movement ownership differs
     */
    public ServicePartConsumption {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(inventoryReference, "inventoryReference");
        Objects.requireNonNull(consumedOn, "consumedOn");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(inventoryMovement, "inventoryMovement");
        if (id < 1 || entityId < 1 || ticketId < 1 || inventoryMovementId < 1 || binId < 1
                || !inventoryReference.matches("SVP[0-9A-Z]{1,13}") || description.isBlank()
                || recordedBy.isBlank() || inventoryMovement.id() != inventoryMovementId
                || inventoryMovement.entityId() != entityId || !inventoryMovement.reference().equals(inventoryReference)
                || !"ISSUE".equals(inventoryMovement.sourceType())
                || !"POSTED".equals(inventoryMovement.status())
                || !consumedOn.equals(inventoryMovement.movementDate())
                || !description.equals(inventoryMovement.description()) || inventoryMovement.lines().isEmpty()
                || inventoryMovement.lines().stream().anyMatch(line -> line.fromBinId() == null
                || line.fromBinId() != binId || line.toBinId() != null)) {
            throw new IllegalArgumentException("Service parts consumption does not match its Inventory movement.");
        }
    }
}