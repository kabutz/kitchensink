// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

/** Selects one entity-scoped fixed-asset depreciation preview for a Workflow batch.
 * @param assetId entity-owned asset identifier
 * @param previewId immutable depreciation preview identifier
 */
public record FixedAssetDepreciationBatchItemRequest(long assetId, long previewId) {
    /** Validates both positive owner identifiers.
     * @throws IllegalArgumentException if either identifier is not positive
     */
    public FixedAssetDepreciationBatchItemRequest {
        if (assetId < 1 || previewId < 1) {
            throw new IllegalArgumentException("Asset and depreciation preview identifiers must be positive.");
        }
    }
}