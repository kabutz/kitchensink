// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

/** Header or line three-way match outcome. */
public enum PayableMatchStatus {
    /** Not yet matched against PO/receipt quantities. */
    UNMATCHED,
    /** Within quantity and price tolerances. */
    MATCHED,
    /** Outside quantity or price tolerance. */
    EXCEPTION
}
