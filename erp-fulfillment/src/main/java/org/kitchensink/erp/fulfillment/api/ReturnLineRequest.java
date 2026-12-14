// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;

/** Partially receivable quantity on an approved Sales return line. */
public record ReturnLineRequest(int salesLineNumber, BigDecimal quantity) {}
