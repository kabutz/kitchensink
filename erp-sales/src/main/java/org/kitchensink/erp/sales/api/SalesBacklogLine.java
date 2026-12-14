// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

/** Order and customer context for one line with outstanding unreserved quantity. */
public record SalesBacklogLine(long orderId, String orderReference, String accountName,
                               SalesOrderLine line) {}
