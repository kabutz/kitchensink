// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;

/** Current cart quantity and Catalog/Inventory details for one selected SKU. */
public record StorefrontCartLine(StorefrontItem item, BigDecimal quantity) {}
