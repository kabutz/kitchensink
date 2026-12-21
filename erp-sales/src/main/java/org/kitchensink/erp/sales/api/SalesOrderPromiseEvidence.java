// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One order-level or immutable customer-promise event-line row in a Sales evidence snapshot.
 * @param orderId entity-scoped Sales order identifier
 * @param orderReference stable Sales order reference
 * @param orderCreatedAt actual Sales order creation instant
 * @param type visible commitment event type, or {@link SalesOrderPromiseEvidenceType#NO_PROMISE}
 * @param eventId identifier of the in-app evidence event, absent for {@code NO_PROMISE}
 * @param revisionNumber promise revision, absent for cancellations and {@code NO_PROMISE}
 * @param previousRevisionId linked prior promise revision for amendments and cancellations
 * @param lineNumber committed or cancelled Sales order line, absent for {@code NO_PROMISE}
 * @param skuId entity-scoped Catalog SKU identifier snapshot
 * @param skuCode SKU code snapshot
 * @param description item description snapshot
 * @param customerAcceptedAt customer acceptance instant
 * @param recordedAt actual Sales persistence instant
 * @param promisedDate customer-promised business date
 * @param entityTimeZone entity zone captured with the promise
 * @param effective whether the event affects the effective commitment
 * @param quantity promised quantity for promises/amendments, or cancelled quantity for cancellations
 * @param unitCode unit associated with {@code quantity}
 * @param baseQuantity optional Catalog-converted base quantity snapshot
 * @param baseUnitCode optional Catalog base unit snapshot
 */
public record SalesOrderPromiseEvidence(long orderId, String orderReference, Instant orderCreatedAt,
                                        SalesOrderPromiseEvidenceType type, Long eventId,
                                        Integer revisionNumber, Long previousRevisionId, Integer lineNumber,
                                        Long skuId, String skuCode, String description,
                                        Instant customerAcceptedAt, Instant recordedAt, LocalDate promisedDate,
                                        String entityTimeZone, Boolean effective, BigDecimal quantity,
                                        String unitCode, BigDecimal baseQuantity, String baseUnitCode) {}