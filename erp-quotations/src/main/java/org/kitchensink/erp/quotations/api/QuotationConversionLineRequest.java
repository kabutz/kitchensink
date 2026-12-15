// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;

/** Requested conversion quantity for an accepted quote line. */
public record QuotationConversionLineRequest(int lineNumber, BigDecimal quantity) {}
