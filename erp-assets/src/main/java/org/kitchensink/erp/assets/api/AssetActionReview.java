// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;

/**
 * Read-only register facts for an explicit operator confirmation; creates no history or journal.
 * @param asset entity-owned asset at review time
 * @param revision opaque register-history revision; rechecked under the asset lock on confirmation
 * @param carryingValue exact disposal carrying value, or null for a transfer review
 */
public record AssetActionReview(Asset asset, long revision, BigDecimal carryingValue) {}
