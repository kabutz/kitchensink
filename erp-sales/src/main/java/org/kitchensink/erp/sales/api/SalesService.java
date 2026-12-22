// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.quotations.api.AcceptedQuotation;

/** Public sales commands and queries; stock movements remain owned by Inventory. */
public interface SalesService {
    /** Reads the current entity commission estimate rate, defaulting to five percent. */
    BigDecimal commissionRate(Actor actor, long entityId);

    /** Sets the entity commission estimate rate; no payroll or financial posting is made. */
    void configureCommissionRate(Actor actor, long entityId, BigDecimal ratePercent);

    /** Creates a priced direct-order draft with Catalog and Pricing snapshots. */
    long createOrder(Actor actor, long entityId, String reference, long accountId, long priceBookId,
                     LocalDate orderDate, String countryCode, List<SalesOrderLineRequest> lines);

    /** Creates an order from accepted quotation lines and records conversion eligibility atomically. */
    long createOrderFromQuote(Actor actor, long entityId, String reference, long quotationId,
                              LocalDate orderDate, List<SalesQuoteLineRequest> lines);

    /**
     * Creates a Sales order from a complete, already-captured checkout snapshot without re-running Pricing.
     * The caller must be the original source persona. Sales persists the supplied financial/address evidence,
     * applies the ordinary CRM credit rules, and reserves each line through its existing Inventory-backed API
     * in this transaction; a failed reservation or source check leaves no partial order. This is the Sales-owned
     * boundary for a future Workflow mapping and does not read Storefront tables or create payment/AR effects.
     * @param actor original source administrator
     * @param entityId owning legal entity
     * @param orderReference entity-unique Sales order reference
     * @param request complete immutable source snapshot and its entity-scoped identity
     * @return persisted Sales order identifier, including on an exact retry
     * @throws IllegalArgumentException if the actor/source, snapshot, references, currency, credit, stock or retry
     *         payload is invalid or conflicts with an existing checkout order
     * @throws SecurityException if the actor cannot change Sales or Inventory in this entity
     */
    long createOrderFromCheckout(Actor actor, long entityId, String orderReference,
                                 SalesCheckoutOrderRequest request);

    /** Reads one order and its immutable item and price snapshots. */
    SalesOrder order(Actor actor, long entityId, long orderId);

    /**
     * Reads origin evidence for up to 100 unique Sales order IDs within one authorized entity. Unknown and
     * out-of-entity IDs are omitted so their existence is not disclosed; callers compare returned IDs with the
     * requested IDs when complete evidence is required. Results are ordered by order ID. An empty input returns no
     * entries; a returned draft order may have no first-submission instant.
     * @param actor authorized reader
     * @param entityId owning legal entity
     * @param orderIds up to 100 unique positive order IDs
     * @return existing entity-owned order origins in ascending order ID
     * @throws IllegalArgumentException if the list is null, exceeds 100 IDs, or contains null, non-positive, or
     *         duplicate IDs
     * @throws SecurityException if the actor cannot read Sales in this entity
     */
    List<SalesOrderOriginSnapshot> orderOriginSnapshots(Actor actor, long entityId, List<Long> orderIds);

    /** Searches orders by literal reference, customer or SKU with an optional lifecycle state, newest first. */
    SalesPage<SalesOrder> searchOrders(Actor actor, long entityId, String text,
                                       SalesOrderStatus status, int page, int size);

    /** Searches orders with an allowlisted sort column and direction.
     * @param actor authorized reader
     * @param entityId owning entity
     * @param text literal reference, customer or SKU filter
     * @param status optional order status
     * @param sort one of reference, date, customer, status, total, or created
     * @param direction asc or desc
     * @param page zero-based page
     * @param size page size from 1 to 100
     * @return bounded matching orders, ordered with a stable ID tie-breaker
     * @throws IllegalArgumentException for invalid filters, paging or sort parameters
     * @throws SecurityException if the actor cannot read Sales in this entity
     */
    SalesPage<SalesOrder> searchOrders(Actor actor, long entityId, String text, SalesOrderStatus status,
                                       String sort, String direction, int page, int size);

    /**
     * Summarizes the full net amount and count of open orders separately by currency. ON_HOLD orders are open;
     * DRAFT, PARTIALLY_CANCELLED, FULFILLED and CANCELLED orders are excluded.
     * @param actor authorized reader
     * @param entityId owning entity
     * @return per-currency totals ordered by currency code
     * @throws IllegalArgumentException if the actor or entity is invalid
     * @throws SecurityException if the actor cannot read Sales in this entity
     */
    List<SalesOrderSummary> openOrderSummary(Actor actor, long entityId);

    /**
     * Counts all orders except DRAFT and CANCELLED by order date, including zero-count days and both bounds.
     * The inclusive range may contain at most 366 calendar days.
     * @param actor authorized reader
     * @param entityId owning entity
     * @param from first included business date
     * @param to last included business date
     * @return one count per day in ascending date order
     * @throws IllegalArgumentException if a bound is null, the range is inverted, or it exceeds 366 days
     * @throws SecurityException if the actor cannot read Sales in this entity
     */
    List<SalesOrderDayCount> orderCountByDay(Actor actor, long entityId, LocalDate from, LocalDate to);

    /**
     * Answers each unique accepted quote input once, in input order, using only linked quote-based Sales orders.
     * An order qualifies when its creation instant is at or after acceptance, before acceptance plus 30 elapsed
     * days, and no later than {@code asOf}; later cancellation does not remove that creation evidence. The batch
     * is bounded to 100 quotes and does not read Quotations tables.
     * @param actor authorized reader
     * @param entityId owning legal entity
     * @param acceptedQuotes unique accepted-quote rows returned by Quotations
     * @param asOf inclusive observation cutoff instant
     * @return one conversion result for each input, preserving input order
     * @throws IllegalArgumentException if any input is invalid, duplicated or the batch exceeds 100 quotes
     * @throws SecurityException if the actor cannot read Sales in this entity
     */
    List<SalesQuoteConversionSummary> quoteConversionSummary(Actor actor, long entityId,
                                                              List<AcceptedQuotation> acceptedQuotes, Instant asOf);

    /**
     * Reads a bounded page of quote-linked orders for the accepted revision within its 30-day observation window.
     * Orders are ordered by creation instant and then order ID; current status is retained, including cancellation.
     * @param actor authorized reader
     * @param entityId owning legal entity
     * @param acceptedQuote accepted quote row returned by Quotations
     * @param asOf inclusive observation cutoff instant
     * @param page zero-based page, from 0 through 1000
     * @param size page size from 1 through 100
     * @return a bounded page of matching Sales orders and the full matching count
     * @throws IllegalArgumentException if the accepted quote, cutoff or paging input is invalid
     * @throws SecurityException if the actor cannot read Sales in this entity
     */
    SalesPage<SalesOrder> quoteConversionOrders(Actor actor, long entityId, AcceptedQuotation acceptedQuote,
                                                Instant asOf, int page, int size);

    /**
     * Reads immutable promise, amendment and customer-cancellation evidence as of an inclusive cutoff.
     * Orders without a visible commitment event return one {@code NO_PROMISE} row; results are ordered by
     * order ID, event ID and line number. A null token starts a page-zero snapshot, and subsequent pages reuse
     * its opaque token so committed changes cannot shift the traversal.
     * @param actor authorized reader
     * @param entityId owning legal entity
     * @param asOf inclusive UTC cutoff for order creation, customer acceptance and Sales recording
     * @param snapshotToken null to start a snapshot, otherwise the token returned by its first page
     * @param page zero-based page, from 0 through 1000
     * @param size page size from 1 through 100
     * @return bounded deterministic evidence page with its stable watermark, token and total row count
     * @throws IllegalArgumentException if the cutoff, token or paging input is invalid, mismatched or expired
     * @throws SecurityException if the actor cannot read Sales in this entity
     */
    SalesOrderPromiseEvidencePage searchOrderPromiseEvidence(Actor actor, long entityId, Instant asOf,
                                                              String snapshotToken, int page, int size);

    /**
     * Reads submitted orders by inclusive entity-local submission dates, including their first-submission line
     * snapshots and typed, signed amendment and cancellation evidence. Status and events are frozen at the token's
     * Sales watermark so later writes cannot shift a traversal. This data-bearing aggregate source is administrator
     * only; it does not read other modules' tables.
     * @param actor authorized administrator
     * @param entityId owning legal entity
     * @param startsOn first inclusive entity-local submission date
     * @param endsOn last inclusive entity-local submission date, no later than the date containing {@code generatedAt}
     * @param generatedAt inclusive cutoff shared with the consuming report
     * @param snapshotToken null to start a page-zero snapshot, otherwise the token returned by its first page
     * @param page zero-based page, from 0 through 1000
     * @param size page size from 1 through 100
     * @return bounded deterministic order page with its stable watermark and token
     * @throws IllegalArgumentException if the dates, cutoff, token or paging input is invalid, mismatched or expired
     * @throws SecurityException if the actor is not an administrator or cannot read this entity
     */
    SalesSubmittedOrderCohortPage searchSubmittedOrderCohort(Actor actor, long entityId, LocalDate startsOn,
                                                              LocalDate endsOn, Instant generatedAt,
                                                              String snapshotToken, int page, int size);

    /**
     * Reads typed amendment and cancellation line events by their inclusive entity-local event dates, independently
     * of the orders' first-submission dates. Each row retains the order, customer, channel, currency and SKU
     * snapshots with its signed quantity and net-amount delta. The source watermark freezes pages against later
     * writes; this data-bearing source is administrator only.
     * @param actor authorized administrator
     * @param entityId owning legal entity
     * @param startsOn first inclusive entity-local event date
     * @param endsOn last inclusive entity-local event date, no later than the date containing {@code generatedAt}
     * @param generatedAt inclusive cutoff shared with the consuming report
     * @param snapshotToken null to start a page-zero snapshot, otherwise the token returned by its first page
     * @param page zero-based page, from 0 through 1000
     * @param size page size from 1 through 100
     * @return bounded deterministic event page with its stable watermark and token
     * @throws IllegalArgumentException if the dates, cutoff, token or paging input is invalid, mismatched or expired
     * @throws SecurityException if the actor is not an administrator or cannot read this entity
     */
    SalesSubmittedOrderAdjustmentEventPage searchSubmittedOrderAdjustmentEvents(
            Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn, Instant generatedAt,
            String snapshotToken, int page, int size);

    /** Lists orders awaiting a credit decision. */
    SalesPage<SalesOrder> holdQueue(Actor actor, long entityId, String text, int page, int size);

    /** Lists order lines with outstanding unreserved quantity. */
    SalesPage<SalesBacklogLine> backlog(Actor actor, long entityId, String text, int page, int size);

    /** Submits a draft and snapshots the current CRM credit state, holding non-approved customers. */
    void submitOrder(Actor actor, long entityId, long orderId);

    /** Releases a credit hold only after CRM reports APPROVED. */
    void releaseCreditHold(Actor actor, long entityId, long orderId, String reason);

    /**
     * Amends a line while preserving its prior commercial and quantity snapshot. The new quantity cannot be below
     * reserved, shipped and cancelled units; unit price is immutable after shipment or invoicing.
     */
    void amendLine(Actor actor, long entityId, long orderId, int lineNumber,
                   BigDecimal newOrderedQuantity, BigDecimal newUnitPrice, String reason);

    /**
     * Records an explicit simulated in-app customer commitment for an order whose current CRM credit decision is
     * APPROVED. Sales snapshots every current order line, the promised date and the entity zone; it does not change
     * order status or quantities. Sales captures accepted and recorded instants from its trusted Clock; callers
     * cannot supply backdated times or an external document reference.
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param orderId order with approved CRM credit
     * @param requestKey stable entity-scoped idempotency key
     * @param promisedDate customer-promised order date
     * @return stable commitment event identifier, including on an exact retry
     * @throws IllegalArgumentException if the order, request key or date is invalid or a commitment already exists
     * @throws SecurityException if the actor cannot change Sales in this entity
     */
    long recordCustomerCommitment(Actor actor, long entityId, long orderId, String requestKey,
                                  LocalDate promisedDate);

    /**
     * Appends a complete customer-accepted promise amendment without changing Sales order quantities or status.
     * The revision is effective for reporting only when both acceptance and database recording occur before the
     * prior promised date begins in that revision's captured zone; later events remain recorded but ineffective.
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param orderId order with an accepted customer commitment
     * @param requestKey stable entity-scoped idempotency key
     * @param promisedDate amended customer-promised order date
     * @param lines new committed quantity for every current order line; zero retains a line with no promised units
     * @return stable amendment event identifier, including on an exact retry
     * @throws IllegalArgumentException if the request, line snapshot or timing is invalid
     * @throws SecurityException if the actor cannot change Sales in this entity
     */
    long amendCustomerCommitment(Actor actor, long entityId, long orderId, String requestKey,
                                 LocalDate promisedDate, List<SalesOrderPromiseLineRequest> lines);

    /**
     * Appends customer-accepted quantities for selected order lines without changing Sales order state or quantities.
     * A cancellation reduces the effective commitment only when acceptance and database recording both precede the
     * prior promised date in its captured zone; later cancellations remain recorded but ineffective.
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param orderId order with an accepted customer commitment
     * @param requestKey stable entity-scoped idempotency key
     * @param lines positive customer-cancelled quantities on distinct committed lines
     * @return stable customer-cancellation event identifier, including on an exact retry
     * @throws IllegalArgumentException if the request, line quantity or remaining committed quantity is invalid
     * @throws SecurityException if the actor cannot change Sales in this entity
     */
    long recordCustomerCancellation(Actor actor, long entityId, long orderId, String requestKey,
                                    List<SalesOrderCustomerCancellationLineRequest> lines);

    /** Reserves an exact order-line quantity in Inventory using a stable retry key. */
    long reserveLine(Actor actor, long entityId, long orderId, int lineNumber, String requestKey,
                     BigDecimal quantity, LocalDate reservedOn, String lotCode, String serialCode);

    /** Releases an active line reservation and restores the quantity to sales backlog. */
    void releaseReservation(Actor actor, long entityId, long reservationId, String reason);

    /** Fulfills an active reservation through Inventory and atomically records shipped quantity.
     * An exact retry with the same fulfillment key returns the original Inventory movement.
     */
    long fulfillReservation(Actor actor, long entityId, long reservationId, String fulfillmentKey);

    /** Fulfills an active reservation through Inventory using the explicit physical shipment date.
     * The date is persisted on the Inventory movement. An exact retry with the same fulfillment key and date
     * returns the original movement; a changed date or reservation is rejected. This operation joins the
     * caller's REQUIRED transaction so the Sales and Inventory effects roll back together.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param reservationId immutable Sales reservation identifier within that entity
     * @param fulfillmentKey stable retry key for this fulfillment
     * @param shippedOn explicit physical shipment business date
     * @return stable Inventory movement identifier, including on exact same-date retries
     * @throws IllegalArgumentException if the reservation/key is invalid, the date is null, or a retry changes
     *         its reservation or date
     * @throws SecurityException if the actor cannot change Sales or Inventory in this entity
     */
    long fulfillReservation(Actor actor, long entityId, long reservationId, String fulfillmentKey,
                            LocalDate shippedOn);

    /** Cancels all remaining order quantity, releasing active reservations and never cancelling shipped units. */
    void cancelRemaining(Actor actor, long entityId, long orderId, String reason);

    /** Creates an idempotent return request bounded by shipped quantity less existing authorizations. */
    long requestReturn(Actor actor, long entityId, long orderId, String reference, String sourceKey,
                       String reason, List<SalesReturnLineRequest> lines);

    /** Approves or rejects a requested return with an explicit decision reason. */
    void decideReturn(Actor actor, long entityId, long returnId, boolean approve, String reason);

    /** Reads one return authorization and its item quantities. */
    SalesReturnAuthorization returnAuthorization(Actor actor, long entityId, long returnId);

    /** Searches return requests by literal reference or order reference and optional state. */
    SalesPage<SalesReturnAuthorization> searchReturns(Actor actor, long entityId, String text,
                                                       SalesReturnStatus status, int page, int size);

    /** Lists one order's reservation and fulfillment history. */
    List<SalesReservation> reservations(Actor actor, long entityId, long orderId);

    /** Reads append-only order lifecycle and amendment events. */
    List<SalesHistory> history(Actor actor, long entityId, long orderId);

    /** Reads append-only return-authorization lifecycle events. */
    List<SalesHistory> returnHistory(Actor actor, long entityId, long returnId);

    /** Searches non-posting commission estimates by order or representative. */
    SalesPage<SalesCommission> commissions(Actor actor, long entityId, String text, int page, int size);

    /** Lists shipped quantities available for Receivables billing. */
    SalesPage<SalesBillingLine> billingCandidates(Actor actor, long entityId, String text, int page, int size);

    /**
     * Records a positive invoice allocation no greater than shipped, uninvoiced quantity. Repeating the same
     * entity/source/order/line/quantity request is a no-op; changed quantity on that key is rejected. This records
     * only an allocation reference and does not create an invoice.
     */
    void recordInvoicedQuantity(Actor actor, long entityId, String sourceKey, long orderId,
                                int lineNumber, BigDecimal quantity);
}
