// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Vendor-return record linked to a supplier delivery and purchase-order line.
 * The {@code financiallyPosted} component reflects Workflow's committed financial posting.
 */
public record SupplierReturn(long id, String reference, long receiptId, int lineNumber,
                             BigDecimal quantity, LocalDate returnedOn, String reason, String status,
                             boolean financiallyPosted) {}
