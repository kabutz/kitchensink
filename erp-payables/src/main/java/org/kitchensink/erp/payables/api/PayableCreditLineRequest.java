// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/** Credit note line against one posted supplier invoice line quantity. */
public record PayableCreditLineRequest(int invoiceLineNumber, BigDecimal quantity) {}
