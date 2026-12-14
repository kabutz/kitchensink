// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Complete immutable routing revision content and stable retry key.
 *
 * @param requestKey entity-local idempotency key
 * @param skuId Catalog SKU routed by this revision
 * @param revisionCode entity-local route revision label for this SKU
 * @param effectiveFrom inclusive start date
 * @param effectiveThrough inclusive end date, or null when open-ended
 * @param operations ordered work-center and time requirements
 */
public record RoutingRevisionRequest(String requestKey, long skuId, String revisionCode,
                                     LocalDate effectiveFrom, LocalDate effectiveThrough,
                                     List<RoutingOperation> operations) {
    private static final int MAX_DECIMAL_PRECISION = 120;
    private static final int MAX_ABS_SCALE = 120;

    /** Validates and normalizes a complete effective-dated route. */
    public RoutingRevisionRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(revisionCode, "revisionCode");
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        Objects.requireNonNull(operations, "operations");
        requestKey = requestKey.trim();
        revisionCode = revisionCode.trim().toUpperCase(Locale.ROOT);
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}") || skuId < 1
                || !revisionCode.matches("[A-Z0-9][A-Z0-9._-]{0,39}")
                || (effectiveThrough != null && effectiveThrough.isBefore(effectiveFrom))) {
            throw new IllegalArgumentException("Routing identity, revision code or effective dates are invalid");
        }
        List<RoutingOperation> ordered = new ArrayList<>(operations);
        ordered.sort(java.util.Comparator.comparingInt(RoutingOperation::sequence));
        Set<Integer> sequences = new HashSet<>();
        for (RoutingOperation operation : ordered) {
            Objects.requireNonNull(operation, "operation");
            if (!sequences.add(operation.sequence())) {
                throw new IllegalArgumentException("Routing operation sequences must be unique");
            }
            requirePersistableDecimal(operation.setupMinutes());
            requirePersistableDecimal(operation.runMinutesPerUnit());
        }
        if (ordered.isEmpty()) {
            throw new IllegalArgumentException("A routing revision must contain at least one operation");
        }
        operations = List.copyOf(ordered);
    }

    private static void requirePersistableDecimal(BigDecimal value) {
        if (value.precision() > MAX_DECIMAL_PRECISION || Math.abs((long) value.scale()) > MAX_ABS_SCALE) {
            throw new IllegalArgumentException("Persisted routing times support at most 120 digits and scale 120");
        }
    }
}