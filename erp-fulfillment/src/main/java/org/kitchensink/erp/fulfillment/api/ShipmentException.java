// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;

/** Shipment exception case and its resolution history. */
public record ShipmentException(long id, String type, String detail, String status,
                                String resolution, Instant openedAt, Instant resolvedAt) {}
