// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Open AR balance for one aging bucket as of a date. */
public record AgingBucket(AgingBucketCode code, BigDecimal amount, int invoiceCount) {}
