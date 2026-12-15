// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.web;

import org.kitchensink.erp.quotations.api.QuotationLine;

/** Aligns immutable prior and current line snapshots for the revision comparison screen. */
public record QuotationRevisionDiffRow(int lineNumber, QuotationLine previous, QuotationLine current) {}
