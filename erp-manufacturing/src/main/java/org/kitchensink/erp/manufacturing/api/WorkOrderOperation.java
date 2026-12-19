// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;

/** Immutable routing operation copied onto a work order when it is released.
 *
 * @param id stable frozen operation identifier
 * @param entityId owning legal entity
 * @param workOrderId owning work order
 * @param operationSequence ordered routing step
 * @param workCenterId assigned work center
 * @param operationName work-center name captured at release
 * @param routingRevisionId effective routing revision copied at release
 */
public record WorkOrderOperation(long id, long entityId, long workOrderId, int operationSequence,
                                 long workCenterId, String operationName, long routingRevisionId) {
    /** Validates the persisted operation identity and its captured display name. */
    public WorkOrderOperation {
        Objects.requireNonNull(operationName, "operationName");
        operationName = operationName.trim();
        if (id < 1 || entityId < 1 || workOrderId < 1 || operationSequence < 1 || workCenterId < 1
                || routingRevisionId < 1 || operationName.isEmpty() || operationName.length() > 120
                || operationName.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Frozen work-order operation identity or name is invalid");
        }
    }
}
