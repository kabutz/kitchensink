// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/** Non-PO expense invoice line: exclusive net amount plus Pricing tax category. */
public record ExpenseLineRequest(String description, BigDecimal netAmount, String taxCategoryCode) {}
