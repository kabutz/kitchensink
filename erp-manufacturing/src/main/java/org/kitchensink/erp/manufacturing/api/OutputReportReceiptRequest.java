// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

/** Selects one successful Inventory receipt line to link to a good-output line.
 *
 * @param movementId verified Inventory receipt movement identifier
 * @param movementLineNumber one-based movement line number
 */
public record OutputReportReceiptRequest(long movementId, int movementLineNumber) {
    /** Validates one selected Inventory receipt line. */
    public OutputReportReceiptRequest {
        if (movementId < 1 || movementLineNumber < 1) {
            throw new IllegalArgumentException("Output-report receipt link is invalid");
        }
    }
}