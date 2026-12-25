// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One explicitly authorized physical return of unused material from a linked WIP source line.
 *
 * @param returnReference entity-unique physical return reference; canonicalized before idempotency lookup
 * @param issueMovementId original Inventory component-issue movement
 * @param issueLineNumber one-based source line within the issue movement
 * @param baseQuantity positive return quantity in the SKU's Catalog base unit
 * @param destinationBinId entity-owned active destination bin for a new physical return
 * @param returnDate physical return date, no earlier than the original issue
 * @param restockable whether returned units re-enter available Inventory stock
 * @param reason required physical explanation, at most 240 Java characters after trimming
 */
public record WipMaterialReturnRequest(String returnReference, long issueMovementId, int issueLineNumber,
                                       BigDecimal baseQuantity, long destinationBinId, LocalDate returnDate,
                                       boolean restockable, String reason) {}