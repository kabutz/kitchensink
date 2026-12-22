// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

/**
 * One immutable order-line adjustment with the Sales snapshots needed for event-date attribution.
 * @param orderId entity-scoped Sales order identifier
 * @param orderReference stable Sales order reference
 * @param accountId entity-scoped customer identifier
 * @param accountReference customer reference snapshot
 * @param accountName customer name snapshot
 * @param currency order currency snapshot
 * @param channelOrigin immutable Sales order creation channel
 * @param skuId entity-scoped Catalog SKU identifier snapshot
 * @param skuCode SKU code snapshot
 * @param description item description snapshot
 * @param unitCode Sales order line unit snapshot
 * @param adjustment typed event, event instant, line number and signed deltas
 */
public record SalesSubmittedOrderAdjustmentEvent(long orderId, String orderReference, long accountId,
                                                  String accountReference, String accountName, String currency,
                                                  SalesOrderChannelOrigin channelOrigin, long skuId, String skuCode,
                                                  String description, String unitCode,
                                                  SalesSubmittedOrderAdjustment adjustment) {}