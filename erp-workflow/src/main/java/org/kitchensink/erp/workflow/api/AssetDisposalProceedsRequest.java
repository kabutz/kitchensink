// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.Locale;

/**
 * Customer and administrator assertion required to create a positive-proceeds asset-disposal receivable.
 * @param crmAccountId same-entity customer owing the disposal proceeds
 * @param buyerObligationReference supporting document or communication reference entered by the administrator
 * @param taxCategoryCode exclusive Pricing tax category effective on the confirmed disposal date
 */
public record AssetDisposalProceedsRequest(long crmAccountId, String buyerObligationReference, String taxCategoryCode) {
    /** Validates and normalizes the evidence accepted by the Receivables owner. */
    public AssetDisposalProceedsRequest {
        if (crmAccountId <= 0) {
            throw new IllegalArgumentException("CRM customer ID must be positive.");
        }
        buyerObligationReference = required(buyerObligationReference, 80, "Buyer-obligation reference");
        taxCategoryCode = code(taxCategoryCode);
    }

    private static String required(String value, int max, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        String normalized = value.strip();
        if (normalized.length() > max) {
            throw new IllegalArgumentException(label + " must be at most " + max + " characters.");
        }
        return normalized;
    }

    private static String code(String value) {
        String normalized = required(value, 30, "Tax category").toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9][A-Z0-9_-]*")) {
            throw new IllegalArgumentException("Tax category must be alphanumeric with hyphens or underscores.");
        }
        return normalized;
    }
}