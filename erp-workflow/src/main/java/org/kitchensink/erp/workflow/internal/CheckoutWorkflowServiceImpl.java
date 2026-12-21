// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.PickWave;
import org.kitchensink.erp.fulfillment.api.PickWaveLine;
import org.kitchensink.erp.fulfillment.api.ShippingRate;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivableSalesInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesShippingCharge;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderRequest;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderAddressSnapshot;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesReservation;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesShippingSnapshot;
import org.kitchensink.erp.storefront.api.StorefrontAddressSnapshot;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSourceLine;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.CheckoutConsumptionResult;
import org.kitchensink.erp.workflow.api.CheckoutSettlementResult;
import org.kitchensink.erp.workflow.api.CheckoutWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Consumes complete Storefront source snapshots into Sales and optionally settles them across adjacent owners. */
public class CheckoutWorkflowServiceImpl implements CheckoutWorkflowService {
    private static final int SUPPORTED_SOURCE_VERSION = 1;
    private static final int MAX_ORDER_REFERENCE = 30;
    private static final int MAX_SETTLEMENT_REFERENCE = 40;
    private static final int MAX_INVOICE_ORDER_LINES_WITH_SHIPPING = 39;
    private static final BigDecimal PARCEL_WEIGHT_KG = new BigDecimal("1.000");
    private static final BigDecimal PARCEL_LENGTH_CM = new BigDecimal("30.00");
    private static final BigDecimal PARCEL_WIDTH_CM = new BigDecimal("20.00");
    private static final BigDecimal PARCEL_HEIGHT_CM = new BigDecimal("15.00");

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final StorefrontService storefront;
    private final SalesService sales;
    private final FulfillmentService fulfillment;
    private final ShipmentPostingWorkflowService shipmentPosting;
    private final ReceivablesService receivables;
    private final Clock clock;

    /** Creates the Storefront-to-Sales coordinator.
     * @param jdbc transaction-aware access to Workflow-owned consumption records
     * @param platform entity authorization, functional-currency reads and audit trail
     * @param storefront owner of complete immutable checkout source snapshots
     * @param sales owner of snapshot-preserving Sales orders and Inventory reservations
     * @param fulfillment owner of the local pick, pack and shipment document
     * @param shipmentPosting owner of atomic physical confirmation and COGS posting
     * @param receivables owner of invoice, payment and allocation posting
     * @param clock source of durable consumption timestamps
     */
    public CheckoutWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform, StorefrontService storefront,
                                       SalesService sales, FulfillmentService fulfillment,
                                       ShipmentPostingWorkflowService shipmentPosting,
                                       ReceivablesService receivables, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.storefront = Objects.requireNonNull(storefront);
        this.sales = Objects.requireNonNull(sales);
        this.fulfillment = Objects.requireNonNull(fulfillment);
        this.shipmentPosting = Objects.requireNonNull(shipmentPosting);
        this.receivables = Objects.requireNonNull(receivables);
        this.clock = Objects.requireNonNull(clock);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public CheckoutConsumptionResult consumeApprovedCheckout(
            Actor actor, long entityId, long checkoutId, String salesOrderReference) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(checkoutId, "Checkout");
        String reference = orderReference(salesOrderReference);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        StorefrontCheckoutSource source = storefront.checkoutSource(actor, entityId, checkoutId);
        validateSource(actor, entity, source, checkoutId);

        CheckoutConsumptionResult prior = stored(entityId, checkoutId);
        if (prior != null) return exactRetry(prior, actor, reference, source);

        // Sales serializes checkout imports on the shared entity row before it creates or replays an order.
        // Rechecking the Workflow row after that owner call lets concurrent exact consumers return its result.
        long salesOrderId = sales.createOrderFromCheckout(actor, entityId, reference, salesRequest(source));
        CheckoutConsumptionResult concurrent = stored(entityId, checkoutId);
        if (concurrent != null) {
            CheckoutConsumptionResult exact = exactRetry(concurrent, actor, reference, source);
            if (exact.salesOrderId() != salesOrderId) {
                throw new IllegalStateException("Workflow and Sales disagree about the consumed checkout order.");
            }
            return exact;
        }

        SalesOrder order = sales.order(actor, entityId, salesOrderId);
        if (!order.reference().equals(reference)) {
            throw new IllegalStateException("Sales returned an order with a different checkout reference.");
        }
        Instant consumedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        jdbc.update("INSERT INTO workflow_checkout_consumption (entity_id, checkout_id, sales_order_id, "
                        + "sales_order_reference, source_actor_id, processed_by_actor_id, "
                        + "source_snapshot_version, consumed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, checkoutId, salesOrderId, order.reference(), source.sourceActorId(), actor.id(),
                source.snapshotVersion(), Timestamp.from(consumedAt));
        platform.recordAuditEvent(actor, "Storefront checkout " + checkoutId
                + " consumed as Sales order " + order.reference());
        return new CheckoutConsumptionResult(entityId, checkoutId, salesOrderId, order.reference(),
                source.sourceActorId(), actor.id(), source.snapshotVersion(), consumedAt);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public CheckoutSettlementResult settleApprovedCheckout(
            Actor actor, long entityId, long checkoutId, String salesOrderReference,
            String shipmentReference, String invoiceReference, String paymentReference,
            String allocationReference, LocalDate settlementDate) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(checkoutId, "Checkout");
        String orderRef = orderReference(salesOrderReference);
        String shipmentRef = settlementReference(shipmentReference, "shipment reference");
        String invoiceRef = settlementReference(invoiceReference, "invoice reference");
        String paymentRef = settlementReference(paymentReference, "payment reference");
        String allocationRef = settlementReference(allocationReference, "allocation reference");
        if (settlementDate == null) throw new IllegalArgumentException("Settlement date is required.");

        LegalEntity entity = platform.legalEntity(actor, entityId);
        StorefrontCheckoutSource source = storefront.checkoutSource(actor, entityId, checkoutId);
        validateSource(actor, entity, source, checkoutId);
        if (source.total() == null || source.total().signum() <= 0) {
            throw new IllegalArgumentException("A positive approved checkout total is required for simulated payment.");
        }
        if (source.lines().size() > MAX_INVOICE_ORDER_LINES_WITH_SHIPPING) {
            throw new IllegalArgumentException("Receivables supports captured-shipping Sales invoices with at most "
                    + MAX_INVOICE_ORDER_LINES_WITH_SHIPPING + " order lines.");
        }

        CheckoutConsumptionResult consumption = consumeApprovedCheckout(actor, entityId, checkoutId, orderRef);
        lockConsumption(entityId, checkoutId);
        CheckoutSettlementResult prior = storedSettlement(entityId, checkoutId);
        if (prior != null) {
            return exactSettlement(prior, actor, source, orderRef, shipmentRef, invoiceRef, paymentRef,
                    allocationRef, settlementDate);
        }

        SalesOrder order = sales.order(actor, entityId, consumption.salesOrderId());
        if (order.status() != SalesOrderStatus.READY_TO_FULFILL) {
            throw new IllegalArgumentException("Only a ready-to-fulfill checkout order can be settled.");
        }
        ShipmentCostPostingRun postingRun = confirmAndPostShipment(actor, source, order, shipmentRef, settlementDate);
        SalesOrder shippedOrder = sales.order(actor, entityId, order.id());
        if (shippedOrder.lines().size() != source.lines().size()) {
            throw new IllegalStateException("Shipped checkout order lines differ from the immutable Storefront source.");
        }
        List<ReceivableSalesInvoiceLine> invoiceLines = shippedOrder.lines().stream()
                .map(line -> invoiceLine(line, source.lines(), postingRun.shipmentId())).toList();
        String receivableSourceKey = "STOREFRONT-CHECKOUT-" + checkoutId;
        var shipping = source.shipping();
        long invoiceId = receivables.createSalesInvoiceWithCapturedLineAmounts(actor, entityId, invoiceRef,
                receivableSourceKey, shippedOrder.id(), settlementDate, invoiceLines,
                new ReceivableSalesShippingCharge(source.currency(), shipping.netAmount(), shipping.taxAmount(),
                        shipping.grossAmount(), shipping.taxCategory(), shipping.taxRuleId(),
                        shipping.taxRatePercent(), shipping.taxInclusive()));
        ReceivableInvoice invoice = receivables.invoice(actor, entityId, invoiceId);
        if (invoice.salesOrderId() == null || invoice.salesOrderId() != shippedOrder.id()
                || invoice.accountId() != source.accountId() || !invoice.currency().equals(source.currency())
                || invoice.grossAmount().compareTo(source.total()) != 0
                || invoice.status() != ReceivableInvoiceStatus.DRAFT) {
            throw new IllegalStateException("Receivables draft differs from checkout source: sales order "
                    + invoice.salesOrderId() + "/" + shippedOrder.id() + ", account " + invoice.accountId() + "/"
                    + source.accountId() + ", currency " + invoice.currency() + "/" + source.currency()
                    + ", gross " + invoice.grossAmount() + "/" + source.total() + ", status " + invoice.status());
        }
        receivables.postInvoice(actor, entityId, invoiceId);
        invoice = receivables.invoice(actor, entityId, invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED
                || invoice.openBalance().compareTo(source.total()) != 0) {
            throw new IllegalStateException("Receivables did not post the full checkout invoice balance.");
        }

        long paymentId = receivables.recordPayment(actor, entityId, paymentRef,
                receivableSourceKey, source.accountId(), invoice.grossAmount(), source.currency(), settlementDate);
        ReceivablePayment payment = receivables.payment(actor, entityId, paymentId);
        if (payment.accountId() != source.accountId() || !payment.currency().equals(source.currency())
                || payment.amount().compareTo(invoice.grossAmount()) != 0
                || payment.status() != ReceivablePaymentStatus.UNALLOCATED) {
            throw new IllegalStateException("Receivables created a payment that differs from the checkout invoice.");
        }
        receivables.allocatePayment(actor, entityId, paymentId, invoiceId, allocationRef, invoice.grossAmount());
        payment = receivables.payment(actor, entityId, paymentId);
        invoice = receivables.invoice(actor, entityId, invoiceId);
        if (payment.status() != ReceivablePaymentStatus.ALLOCATED
                || payment.allocatedAmount().compareTo(invoice.grossAmount()) != 0
                || payment.remainingAmount().signum() != 0 || invoice.openBalance().signum() != 0
                || payment.allocations().size() != 1
                || payment.allocations().getFirst().invoiceId() != invoiceId) {
            throw new IllegalStateException("The simulated checkout payment was not fully allocated to its invoice.");
        }

        String auditDescription = settlementAuditDescription(checkoutId, orderRef, shipmentRef, invoiceRef, paymentRef);
        platform.recordAuditEvent(actor, auditDescription);
        Instant settledAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        CheckoutSettlementResult result = new CheckoutSettlementResult(entityId, checkoutId, shippedOrder.id(),
                orderRef, postingRun.shipmentId(), shipmentRef, postingRun.runId(), invoiceId, invoiceRef,
                paymentId, paymentRef, allocationRef, settlementDate, source.currency(), invoice.grossAmount(),
                source.sourceActorId(), actor.id(), source.snapshotVersion(), settledAt);
        jdbc.update("INSERT INTO workflow_checkout_settlement (entity_id, checkout_id, sales_order_id, "
                        + "sales_order_reference, shipment_id, shipment_reference, shipment_posting_run_id, "
                        + "invoice_id, invoice_reference, payment_id, payment_reference, allocation_reference, "
                        + "settlement_date, currency, gross_amount, source_actor_id, processed_by_actor_id, "
                        + "source_snapshot_version, settled_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                result.entityId(), result.checkoutId(), result.salesOrderId(), result.salesOrderReference(),
                result.shipmentId(), result.shipmentReference(), result.shipmentPostingRunId(),
                result.invoiceId(), result.invoiceReference(), result.paymentId(), result.paymentReference(),
                result.allocationReference(), result.settlementDate(), result.currency(), result.grossAmount(),
                result.sourceActorId(), result.processedByActorId(), result.sourceSnapshotVersion(),
                Timestamp.from(result.settledAt()));
        return result;
    }

    private ShipmentCostPostingRun confirmAndPostShipment(Actor actor, StorefrontCheckoutSource source,
                                                          SalesOrder order, String shipmentReference,
                                                          LocalDate shippedOn) {
        List<SalesReservation> reservations = sales.reservations(actor, source.entityId(), order.id());
        List<SalesReservation> activeReservations = reservations.stream()
                .filter(reservation -> reservation.status().equals("ACTIVE")).toList();
        if (activeReservations.isEmpty() || activeReservations.size() != reservations.size()) {
            throw new IllegalArgumentException("Every checkout order line must have an active Inventory reservation.");
        }
        for (SalesOrderLine orderLine : order.lines()) {
            BigDecimal reservedQuantity = activeReservations.stream()
                    .filter(reservation -> reservation.lineNumber() == orderLine.lineNumber())
                    .map(SalesReservation::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (reservedQuantity.compareTo(orderLine.orderedQuantity()) != 0) {
                throw new IllegalArgumentException("Checkout reservations do not cover Sales order line "
                        + orderLine.lineNumber() + ".");
            }
        }
        long waveId = fulfillment.createPickWave(actor, source.entityId(), internalReference(source.checkoutId(), "WAVE"),
                order.id(), activeReservations.stream().map(SalesReservation::id).toList());
        fulfillment.releasePickWave(actor, source.entityId(), waveId);
        PickWave wave = fulfillment.pickWave(actor, source.entityId(), waveId);
        if (wave.lines().isEmpty()) throw new IllegalStateException("Fulfillment created an empty checkout pick wave.");
        for (PickWaveLine line : wave.lines()) {
            fulfillment.recordPick(actor, source.entityId(), waveId, line.lineNumber(), line.reservedQuantity());
        }
        PickWave pickedWave = fulfillment.pickWave(actor, source.entityId(), waveId);
        if (!"PICKED".equals(pickedWave.status().name())) {
            throw new IllegalStateException("Fulfillment did not fully pick the checkout order.");
        }
        var shipTo = source.shipTo();
        long shipmentId = fulfillment.createShipment(actor, source.entityId(), shipmentReference, waveId,
                source.accountName(), settlementAddress(shipTo), shipTo.city(), shipTo.postalCode(),
                shipTo.countryCode());
        long parcelId = fulfillment.createParcel(actor, source.entityId(), shipmentId,
                internalReference(source.checkoutId(), "PARCEL"), "CARTON", PARCEL_WEIGHT_KG,
                PARCEL_LENGTH_CM, PARCEL_WIDTH_CM, PARCEL_HEIGHT_CM);
        for (PickWaveLine line : pickedWave.lines()) {
            if (line.pickedQuantity().compareTo(line.reservedQuantity()) != 0) {
                throw new IllegalStateException("Fulfillment has an incomplete picked checkout line.");
            }
            fulfillment.addParcelLine(actor, source.entityId(), shipmentId, parcelId,
                    line.lineNumber(), line.pickedQuantity());
        }
        List<ShippingRate> rates = fulfillment.simulateRates(actor, source.entityId(), shipmentId,
                internalReference(source.checkoutId(), "RATE"));
        if (rates.isEmpty()) throw new IllegalStateException("Local Fulfillment rate simulator returned no rates.");
        fulfillment.selectRate(actor, source.entityId(), shipmentId, rates.getFirst().id());
        fulfillment.markPacked(actor, source.entityId(), shipmentId);
        ShipmentCostPostingRun postingRun = shipmentPosting.confirmShipmentAndPostCogs(
                actor, source.entityId(), shipmentId, shippedOn);
        if (postingRun.shipmentId() != shipmentId || !postingRun.shippedOn().equals(shippedOn)) {
            throw new IllegalStateException("Workflow returned shipment-cost evidence for a different shipment or date.");
        }
        return postingRun;
    }

    private ReceivableSalesInvoiceLine invoiceLine(SalesOrderLine line,
                                                   List<StorefrontCheckoutSourceLine> sourceLines,
                                                   long shipmentId) {
        BigDecimal billable = line.shippedQuantity().subtract(line.invoicedQuantity());
        if (billable.signum() <= 0) {
            throw new IllegalStateException("Fulfilled checkout order line has no uninvoiced quantity.");
        }
        StorefrontCheckoutSourceLine captured = sourceLines.stream()
                .filter(sourceLine -> sourceLine.lineNumber() == line.lineNumber())
                .findFirst().orElseThrow(() -> new IllegalStateException(
                        "Storefront source is missing Sales order line " + line.lineNumber() + "."));
        if (billable.compareTo(line.orderedQuantity()) != 0 || billable.compareTo(captured.quantity()) != 0) {
            throw new IllegalStateException("Checkout invoice line must match the complete captured shipment quantity.");
        }
        return new ReceivableSalesInvoiceLine(line.lineNumber(), billable, shipmentId,
                captured.netAmount(), captured.taxAmount(), captured.grossAmount());
    }

    private String settlementAddress(StorefrontAddressSnapshot address) {
        return address.line1() + (address.line2().isBlank() ? "" : ", " + address.line2())
                + (address.region().isBlank() ? "" : ", " + address.region());
    }

    private String internalReference(long checkoutId, String suffix) {
        return "WF-CHECKOUT-" + checkoutId + "-" + suffix;
    }

    private String settlementAuditDescription(long checkoutId, String orderReference, String shipmentReference,
                                              String invoiceReference, String paymentReference) {
        return "Storefront checkout " + checkoutId + " settled as Sales order " + orderReference
                + ", shipment " + shipmentReference + ", invoice " + invoiceReference
                + " and payment " + paymentReference;
    }

    private void lockConsumption(long entityId, long checkoutId) {
        List<Long> matches = jdbc.query("SELECT checkout_id FROM workflow_checkout_consumption "
                        + "WHERE entity_id = ? AND checkout_id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, checkoutId);
        if (matches.size() != 1) {
            throw new IllegalStateException("The checkout consumption was not persisted before settlement.");
        }
    }

    private CheckoutSettlementResult storedSettlement(long entityId, long checkoutId) {
        List<CheckoutSettlementResult> results = jdbc.query("SELECT entity_id, checkout_id, sales_order_id, "
                        + "sales_order_reference, shipment_id, shipment_reference, shipment_posting_run_id, "
                        + "invoice_id, invoice_reference, payment_id, payment_reference, allocation_reference, "
                        + "settlement_date, currency, gross_amount, source_actor_id, processed_by_actor_id, "
                        + "source_snapshot_version, settled_at FROM workflow_checkout_settlement "
                        + "WHERE entity_id = ? AND checkout_id = ?",
                (rs, row) -> new CheckoutSettlementResult(rs.getLong("entity_id"), rs.getLong("checkout_id"),
                        rs.getLong("sales_order_id"), rs.getString("sales_order_reference"),
                        rs.getLong("shipment_id"), rs.getString("shipment_reference"),
                        rs.getLong("shipment_posting_run_id"), rs.getLong("invoice_id"),
                        rs.getString("invoice_reference"), rs.getLong("payment_id"),
                        rs.getString("payment_reference"), rs.getString("allocation_reference"),
                        rs.getDate("settlement_date").toLocalDate(), rs.getString("currency"),
                        rs.getBigDecimal("gross_amount"), rs.getString("source_actor_id"),
                        rs.getString("processed_by_actor_id"), rs.getInt("source_snapshot_version"),
                        rs.getTimestamp("settled_at").toInstant()), entityId, checkoutId);
        if (results.size() > 1) throw new IllegalStateException("Checkout has multiple Workflow settlement records.");
        return results.isEmpty() ? null : results.getFirst();
    }

    private CheckoutSettlementResult exactSettlement(CheckoutSettlementResult prior, Actor actor,
                                                      StorefrontCheckoutSource source, String orderReference,
                                                      String shipmentReference, String invoiceReference,
                                                      String paymentReference, String allocationReference,
                                                      LocalDate settlementDate) {
        if (!prior.salesOrderReference().equals(orderReference)
                || !prior.shipmentReference().equals(shipmentReference)
                || !prior.invoiceReference().equals(invoiceReference)
                || !prior.paymentReference().equals(paymentReference)
                || !prior.allocationReference().equals(allocationReference)
                || !prior.settlementDate().equals(settlementDate)
                || !prior.sourceActorId().equals(actor.id())
                || !prior.processedByActorId().equals(actor.id())
                || prior.sourceSnapshotVersion() != source.snapshotVersion()
                || !prior.currency().equals(source.currency())
                || prior.grossAmount().compareTo(source.total()) != 0) {
            throw new IllegalArgumentException("Checkout was already settled with different source or settlement data.");
        }
        return prior;
    }

    private String settlementReference(String value, String label) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > MAX_SETTLEMENT_REFERENCE
                || !normalized.matches("[A-Z0-9][A-Z0-9-]*")) {
            throw new IllegalArgumentException(label + " must contain 1-40 letters, digits or hyphens.");
        }
        return normalized;
    }

    private void validateSource(Actor actor, LegalEntity entity, StorefrontCheckoutSource source, long checkoutId) {
        if (source.entityId() != entity.id() || source.checkoutId() != checkoutId) {
            throw new IllegalArgumentException("Storefront checkout source does not match the requested entity and ID.");
        }
        if (!actor.id().equals(source.sourceActorId())) {
            throw new SecurityException("Only the original Storefront persona may consume this checkout source.");
        }
        if (source.status() != StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW) {
            throw new IllegalArgumentException("Only an approved pending Storefront checkout can be consumed.");
        }
        if (source.snapshotVersion() != SUPPORTED_SOURCE_VERSION || source.accountId() < 1
                || source.priceBookId() < 1 || source.lines().isEmpty()
                || source.billTo() == null || source.shipTo() == null || source.shipping() == null) {
            throw new IllegalArgumentException("Storefront checkout source is incomplete or unsupported.");
        }
        if (!entity.currency().equals(source.currency())
                || !entity.currency().equals(source.functionalCurrency())) {
            throw new IllegalArgumentException("Checkout target and functional currencies must match the entity.");
        }
    }

    private CheckoutConsumptionResult stored(long entityId, long checkoutId) {
        List<CheckoutConsumptionResult> results = jdbc.query("SELECT entity_id, checkout_id, sales_order_id, "
                        + "sales_order_reference, source_actor_id, processed_by_actor_id, "
                        + "source_snapshot_version, consumed_at FROM workflow_checkout_consumption "
                        + "WHERE entity_id = ? AND checkout_id = ?",
                (rs, row) -> new CheckoutConsumptionResult(rs.getLong("entity_id"), rs.getLong("checkout_id"),
                        rs.getLong("sales_order_id"), rs.getString("sales_order_reference"),
                        rs.getString("source_actor_id"), rs.getString("processed_by_actor_id"),
                        rs.getInt("source_snapshot_version"), rs.getTimestamp("consumed_at").toInstant()),
                entityId, checkoutId);
        if (results.size() > 1) throw new IllegalStateException("Checkout has multiple Workflow consumption records.");
        return results.isEmpty() ? null : results.getFirst();
    }

    private CheckoutConsumptionResult exactRetry(CheckoutConsumptionResult prior, Actor actor, String reference,
                                                 StorefrontCheckoutSource source) {
        if (!prior.salesOrderReference().equals(reference)
                || !prior.sourceActorId().equals(actor.id())
                || !prior.processedByActorId().equals(actor.id())
                || prior.sourceSnapshotVersion() != source.snapshotVersion()) {
            throw new IllegalArgumentException("Checkout was already consumed with different source or order data.");
        }
        return prior;
    }

    private SalesCheckoutOrderRequest salesRequest(StorefrontCheckoutSource source) {
        List<SalesCheckoutOrderLineRequest> lines = source.lines().stream()
                .map(this::salesLine).toList();
        StorefrontAddressSnapshot billTo = source.billTo();
        StorefrontAddressSnapshot shipTo = source.shipTo();
        var shipping = source.shipping();
        return new SalesCheckoutOrderRequest(source.checkoutId(), source.sourceActorId(), source.snapshotVersion(),
                source.accountId(), source.accountReference(), source.accountName(), source.priceBookId(),
                source.pricedOn(), source.sourceCurrency(), source.currency(), source.functionalCurrency(),
                source.fxRate(), source.fxAsOf(), salesAddress(billTo), salesAddress(shipTo),
                new SalesShippingSnapshot(shipping.optionCode(), shipping.methodCode(), shipping.description(),
                        shipping.sourceNet(), shipping.sourceTax(), shipping.sourceGross(), shipping.netAmount(),
                        shipping.taxAmount(), shipping.grossAmount(), shipping.taxCategory(), shipping.taxRuleId(),
                        shipping.taxRatePercent(), shipping.taxInclusive()), lines, source.sourceMerchandiseNet(),
                source.sourceMerchandiseTax(), source.sourceMerchandiseGross(), source.sourceTotal(),
                source.merchandiseNet(), source.merchandiseTax(), source.merchandiseGross(), source.total());
    }

    private SalesCheckoutOrderLineRequest salesLine(StorefrontCheckoutSourceLine line) {
        return new SalesCheckoutOrderLineRequest(line.lineNumber(), line.skuId(), line.sku(), line.itemName(),
                line.unitCode(), line.quantity(), line.sourceBaseUnitPrice(), line.sourceEffectiveUnitPrice(),
                line.sourceSubtotal(), line.sourcePromotionDiscount(), line.sourceCouponDiscount(), line.sourceDiscount(),
                line.sourceNetAmount(), line.sourceTaxAmount(), line.sourceGrossAmount(), line.targetBaseUnitPrice(),
                line.targetEffectiveUnitPrice(), line.targetSubtotal(), line.targetDiscount(), line.netAmount(),
                line.taxAmount(), line.grossAmount(), line.taxCategory(), line.taxRuleId(), line.taxRatePercent(),
                line.taxInclusive(), line.promotionCode(), line.couponCode());
    }

    private SalesOrderAddressSnapshot salesAddress(StorefrontAddressSnapshot address) {
        return new SalesOrderAddressSnapshot(address.crmAddressId(), address.crmRevision(), address.line1(),
                address.line2(), address.city(), address.region(), address.postalCode(), address.countryCode());
    }

    private String orderReference(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > MAX_ORDER_REFERENCE
                || !normalized.matches("[A-Z0-9][A-Z0-9-]*")) {
            throw new IllegalArgumentException("Sales order reference must contain 1-30 letters, digits or hyphens.");
        }
        return normalized;
    }

    private void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN || actor.id() == null || actor.id().isBlank()) {
            throw new SecurityException("Only the original administrator persona may consume or settle a checkout.");
        }
    }

    private void requirePositive(long value, String label) {
        if (value < 1) throw new IllegalArgumentException(label + " identifier must be positive.");
    }
}