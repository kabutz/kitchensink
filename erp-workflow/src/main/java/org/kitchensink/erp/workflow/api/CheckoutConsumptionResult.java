// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.Instant;

/** Durable identity of one Storefront source consumed into a Sales order.
 * @param entityId owning legal entity
 * @param checkoutId entity-scoped Storefront checkout identity
 * @param salesOrderId Sales-owned order identifier
 * @param salesOrderReference persisted entity-unique Sales order reference
 * @param sourceActorId original persona that created the checkout source
 * @param processedByActorId administrator that consumed the source; currently the original persona
 * @param sourceSnapshotVersion complete Storefront source schema version consumed
 * @param consumedAt UTC instant the Workflow consumption committed
 */
public record CheckoutConsumptionResult(long entityId, long checkoutId, long salesOrderId,
                                        String salesOrderReference, String sourceActorId,
                                        String processedByActorId, int sourceSnapshotVersion,
                                        Instant consumedAt) {}