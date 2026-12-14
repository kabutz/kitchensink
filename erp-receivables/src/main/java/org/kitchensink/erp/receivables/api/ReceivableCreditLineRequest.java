// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Credit note line against one posted invoice line quantity. */
public record ReceivableCreditLineRequest(int invoiceLineNumber, BigDecimal quantity) {}
