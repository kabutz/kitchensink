// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Read-only readiness and exact source amounts for an explicitly selected fixed-asset depreciation batch.
 * @param items deterministic source and readiness rows
 */
public record FixedAssetDepreciationBatchPreview(List<Item> items) {
    /** Copies the selected preview rows. */
    public FixedAssetDepreciationBatchPreview {
        items = List.copyOf(items);
    }

    /** Result of checking one selected depreciation preview. */
    public enum Readiness {
        /** The approved preview has a positive amount and is eligible for posting. */
        READY,
        /** The preview exists but has not been approved by Assets. */
        NOT_APPROVED,
        /** The approved preview has no positive charge to post. */
        ZERO_CHARGE,
        /** The preview identifier does not belong to the selected asset and entity. */
        NOT_FOUND
    }

    /** Read-only source summary for one selected preview.
     * @param itemNumber one-based position after sorting by asset and preview identifiers
     * @param assetId selected same-entity asset identifier
     * @param previewId selected depreciation preview identifier
     * @param readiness current source eligibility
     * @param amount exact preview amount, or {@code null} when the preview was not found
     * @param currency entity functional currency, or {@code null} when the preview was not found
     * @param postingDate month-end date, or {@code null} when the preview was not found
     * @param detail bounded readiness explanation
     */
    public record Item(int itemNumber, long assetId, long previewId, Readiness readiness, BigDecimal amount,
                       String currency, LocalDate postingDate, String detail) {
        /** Validates the selected source summary. */
        public Item {
            if (itemNumber < 1 || assetId < 1 || previewId < 1) {
                throw new IllegalArgumentException("Fixed-asset batch item identifiers are invalid.");
            }
            Objects.requireNonNull(readiness, "readiness");
            detail = detail == null ? "" : detail;
            if (readiness == Readiness.NOT_FOUND) {
                if (amount != null || currency != null || postingDate != null) {
                    throw new IllegalArgumentException("A missing depreciation preview cannot carry source facts.");
                }
            } else if (amount == null || currency == null || postingDate == null || amount.signum() < 0) {
                throw new IllegalArgumentException("A found depreciation preview requires valid source facts.");
            }
            if (readiness == Readiness.READY && amount.signum() <= 0
                    || readiness == Readiness.ZERO_CHARGE && amount.signum() != 0) {
                throw new IllegalArgumentException("Depreciation preview readiness does not match its amount.");
            }
        }
    }
}