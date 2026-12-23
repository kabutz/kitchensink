// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentReturn;
import org.kitchensink.erp.fulfillment.api.PickWave;
import org.kitchensink.erp.fulfillment.api.PickWaveLine;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.fulfillment.api.ShippingRate;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedPaymentRefund;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedRefundRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditNote;
import org.kitchensink.erp.receivables.api.ReceivableCreditStatus;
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
import org.kitchensink.erp.sales.api.SalesReturnAuthorization;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesShippingSnapshot;
import org.kitchensink.erp.storefront.api.StorefrontAddressSnapshot;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSourceLine;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.CheckoutConsumptionResult;
import org.kitchensink.erp.workflow.api.CheckoutRefundLineRequest;
import org.kitchensink.erp.workflow.api.CheckoutRefundRequest;
import org.kitchensink.erp.workflow.api.CheckoutRefundResult;
import org.kitchensink.erp.workflow.api.CheckoutSettlementResult;
import org.kitchensink.erp.workflow.api.CheckoutWorkflowService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingResult;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates Storefront checkout consumption, settlement, and transactional partial return/refund workflows. */
public class CheckoutWorkflowServiceImpl implements CheckoutWorkflowService {
    private static final int SUPPORTED_SOURCE_VERSION = 1;
    private static final int MAX_ORDER_REFERENCE = 30;
    private static final int MAX_SETTLEMENT_REFERENCE = 40;
    private static final int MAX_INVOICE_ORDER_LINES_WITH_SHIPPING = 39;
    private static final BigDecimal PARCEL_WEIGHT_KG = new BigDecimal("1.000");
    private static final BigDecimal PARCEL_LENGTH_CM = new BigDecimal("30.00");
    private static final BigDecimal PARCEL_WIDTH_CM = new BigDecimal("20.00");
    private static final BigDecimal PARCEL_HEIGHT_CM = new BigDecimal("15.00");
    private static final int MAX_RETURN_LINES = 25;

    private record StoredCheckoutRefund(CheckoutRefundResult result, String requestHash) {}

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final StorefrontService storefront;
    private final SalesService sales;
    private final FulfillmentService fulfillment;
    private final ShipmentPostingWorkflowService shipmentPosting;
    private final CustomerReturnPostingWorkflowService returnPosting;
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
                                       CustomerReturnPostingWorkflowService returnPosting,
                                       ReceivablesService receivables, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.storefront = Objects.requireNonNull(storefront);
        this.sales = Objects.requireNonNull(sales);
        this.fulfillment = Objects.requireNonNull(fulfillment);
        this.shipmentPosting = Objects.requireNonNull(shipmentPosting);
        this.returnPosting = Objects.requireNonNull(returnPosting);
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

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public CheckoutRefundResult returnAndRefundCheckout(
            Actor actor, long entityId, long checkoutId, CheckoutRefundRequest request) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(checkoutId, "Checkout");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        StorefrontCheckoutSource source = storefront.checkoutSource(actor, entityId, checkoutId);
        validateSource(actor, entity, source, checkoutId);

        CheckoutSettlementResult settlement = storedSettlement(entityId, checkoutId);
        if (settlement == null) {
            throw new IllegalArgumentException("Only a settled checkout can be returned and refunded.");
        }
        if (!settlement.sourceActorId().equals(actor.id())
                || !settlement.processedByActorId().equals(actor.id())
                || !settlement.sourceActorId().equals(source.sourceActorId())
                || settlement.sourceSnapshotVersion() != source.snapshotVersion()
                || !settlement.currency().equals(source.currency())
                || settlement.grossAmount().compareTo(source.total()) != 0) {
            throw new IllegalArgumentException("Checkout settlement no longer matches its authorized source.");
        }
        CheckoutRefundRequest normalized = normalizeRefundRequest(request, source, settlement);
        String requestHash = checkoutRefundHash(actor, entityId, checkoutId, normalized);

        lockSettlement(entityId, checkoutId);
        StoredCheckoutRefund prior = storedCheckoutRefund(entityId, normalized.refundReference());
        if (prior != null) return exactRefund(prior, entityId, checkoutId, requestHash);

        List<SalesReturnLineRequest> salesLines = normalized.lines().stream()
                .map(line -> new SalesReturnLineRequest(line.salesLineNumber(), line.quantity())).toList();
        long salesReturnId = sales.requestReturn(actor, entityId, settlement.salesOrderId(),
                normalized.salesReturnReference(), normalized.salesReturnSourceKey(), normalized.reason(), salesLines);
        SalesReturnAuthorization authorization = sales.returnAuthorization(actor, entityId, salesReturnId);
        validateSalesReturn(authorization, settlement, normalized);
        if (authorization.status() == SalesReturnStatus.REQUESTED) {
            sales.decideReturn(actor, entityId, salesReturnId, true, normalized.reason());
            authorization = sales.returnAuthorization(actor, entityId, salesReturnId);
        }
        if (authorization.status() != SalesReturnStatus.APPROVED) {
            throw new IllegalArgumentException("Checkout refund requires an approved Sales return.");
        }

        List<ReturnLineRequest> fulfillmentLines = normalized.lines().stream()
                .map(line -> new ReturnLineRequest(line.salesLineNumber(), line.quantity())).toList();
        long fulfillmentReturnId = fulfillment.receiveReturn(actor, entityId,
                normalized.fulfillmentReturnReference(), salesReturnId, fulfillmentLines);
        inspectAndValidateReturn(actor, entityId, fulfillmentReturnId, salesReturnId, normalized);

        CustomerReturnPostingResult disposition = returnPosting.postReturnDispositionAndReverseCogs(
                actor, entityId, fulfillmentReturnId, normalized.destinationBinId(), normalized.refundDate());
        validateReturnDisposition(disposition, entityId, settlement, salesReturnId, fulfillmentReturnId, normalized);

        List<ReceivableCreditLineRequest> creditLines = normalized.lines().stream()
                .map(line -> new ReceivableCreditLineRequest(line.salesLineNumber(), line.quantity())).toList();
        ReceivableAllocatedRefundRequest refundRequest = new ReceivableAllocatedRefundRequest(
                settlement.paymentId(), settlement.invoiceId(), settlement.allocationReference(),
                salesReturnId, fulfillmentReturnId, normalized.creditNoteReference(), normalized.refundDate(),
                normalized.reason(), creditLines);
        ReceivableAllocatedPaymentRefund refund = receivables.refundAllocatedPayment(
                actor, entityId, normalized.refundReference(), refundRequest);
        ReceivableCreditNote credit = receivables.creditNote(actor, entityId, refund.creditNoteId());
        validateAllocatedRefund(actor, refund, credit, entity, settlement, salesReturnId,
                fulfillmentReturnId, normalized);

        Instant recordedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        CheckoutRefundResult result = new CheckoutRefundResult(entityId, checkoutId,
                settlement.salesOrderId(), settlement.salesOrderReference(), settlement.shipmentId(),
                settlement.shipmentReference(), settlement.invoiceId(), settlement.invoiceReference(),
                settlement.paymentId(), settlement.paymentReference(), settlement.allocationReference(),
                salesReturnId, normalized.salesReturnReference(), normalized.salesReturnSourceKey(),
                fulfillmentReturnId, normalized.fulfillmentReturnReference(), credit.id(), credit.reference(),
                refund.id(), refund.reference(), refund.creditJournalId(), refund.refundJournalId(),
                disposition.returnCogsJournalId(), normalized.destinationBinId(), normalized.refundDate(),
                refund.currency(), refund.amount(), disposition.inventoryValueRestored(),
                source.sourceActorId(), actor.id(), source.snapshotVersion(), recordedAt);
        persistCheckoutRefund(result, requestHash);
        platform.recordAuditEvent(actor, refundAuditDescription(checkoutId, normalized));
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

    private CheckoutRefundRequest normalizeRefundRequest(CheckoutRefundRequest request,
                                                         StorefrontCheckoutSource source,
                                                         CheckoutSettlementResult settlement) {
        if (request == null) throw new IllegalArgumentException("Checkout refund request is required.");
        String salesReturnReference = settlementReference(request.salesReturnReference(), "Sales return reference");
        String salesReturnSourceKey = sourceKey(request.salesReturnSourceKey());
        String reason = request.reason() == null ? "" : request.reason().trim();
        if (reason.isEmpty() || reason.length() > 240) {
            throw new IllegalArgumentException("Checkout return reason must contain 1-240 characters.");
        }
        String fulfillmentReference = settlementReference(
                request.fulfillmentReturnReference(), "Fulfillment return reference");
        String creditReference = settlementReference(request.creditNoteReference(), "Credit-note reference");
        String refundReference = settlementReference(request.refundReference(), "Refund reference");
        requirePositive(request.destinationBinId(), "Destination bin");
        if (request.refundDate() == null || request.refundDate().isBefore(settlement.settlementDate())) {
            throw new IllegalArgumentException("Checkout refund date cannot precede the settlement date.");
        }
        if (request.lines() == null || request.lines().isEmpty() || request.lines().size() > MAX_RETURN_LINES) {
            throw new IllegalArgumentException("Checkout refund must contain between one and 25 return lines.");
        }
        TreeMap<Integer, CheckoutRefundLineRequest> orderedLines = new TreeMap<>();
        Set<Integer> sourceLines = new HashSet<>();
        for (StorefrontCheckoutSourceLine sourceLine : source.lines()) {
            sourceLines.add(sourceLine.lineNumber());
        }
        for (CheckoutRefundLineRequest line : request.lines()) {
            if (line == null || line.salesLineNumber() < 1 || !sourceLines.contains(line.salesLineNumber())
                    || line.quantity() == null || line.quantity().signum() <= 0 || line.quantity().scale() > 6
                    || line.condition() == null || line.condition() == ReturnCondition.PENDING
                    || line.inspectionNotes() == null || line.inspectionNotes().isBlank()
                    || line.inspectionNotes().length() > 240) {
                throw new IllegalArgumentException("Checkout refund line is incomplete or invalid.");
            }
            StorefrontCheckoutSourceLine sourceLine = source.lines().stream()
                    .filter(candidate -> candidate.lineNumber() == line.salesLineNumber())
                    .findFirst().orElseThrow();
            if (line.quantity().compareTo(sourceLine.quantity()) > 0) {
                throw new IllegalArgumentException("Checkout refund quantity exceeds its captured Sales line.");
            }
            if (orderedLines.putIfAbsent(line.salesLineNumber(), line) != null) {
                throw new IllegalArgumentException("A checkout Sales line may appear only once per refund.");
            }
        }
        return new CheckoutRefundRequest(salesReturnReference, salesReturnSourceKey, reason,
                fulfillmentReference, creditReference, refundReference, request.destinationBinId(),
                request.refundDate(), List.copyOf(orderedLines.values()));
    }

    private String sourceKey(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > 60 || !normalized.matches("[A-Z0-9][A-Z0-9-]*")) {
            throw new IllegalArgumentException("Sales return source key must contain 1-60 letters, digits or hyphens.");
        }
        return normalized;
    }

    private void validateSalesReturn(SalesReturnAuthorization authorization, CheckoutSettlementResult settlement,
                                     CheckoutRefundRequest request) {
        if (authorization.orderId() != settlement.salesOrderId()
                || !authorization.reference().equals(request.salesReturnReference())
                || !authorization.sourceKey().equals(request.salesReturnSourceKey())
                || !authorization.reason().equals(request.reason())
                || authorization.lines().size() != request.lines().size()) {
            throw new IllegalArgumentException("Sales return does not match the settled checkout request.");
        }
        Map<Integer, BigDecimal> quantities = new TreeMap<>();
        for (var line : authorization.lines()) {
            if (quantities.putIfAbsent(line.lineNumber(), line.authorizedQuantity()) != null) {
                throw new IllegalStateException("Sales return contains duplicate line evidence.");
            }
        }
        for (CheckoutRefundLineRequest line : request.lines()) {
            BigDecimal authorized = quantities.get(line.salesLineNumber());
            if (authorized == null || authorized.compareTo(line.quantity()) != 0) {
                throw new IllegalArgumentException("Sales return quantity differs from the checkout refund request.");
            }
        }
    }

    private FulfillmentReturn inspectAndValidateReturn(Actor actor, long entityId, long fulfillmentReturnId,
                                                       long salesReturnId, CheckoutRefundRequest request) {
        FulfillmentReturn receipt = fulfillment.returnDocument(actor, entityId, fulfillmentReturnId);
        if (receipt.entityId() != entityId || receipt.id() != fulfillmentReturnId
                || receipt.salesReturnId() != salesReturnId
                || !receipt.reference().equals(request.fulfillmentReturnReference())
                || receipt.lines().size() != request.lines().size()) {
            throw new IllegalArgumentException("Fulfillment return does not match the approved checkout Sales return.");
        }
        Map<Integer, CheckoutRefundLineRequest> requestedBySalesLine = new TreeMap<>();
        for (CheckoutRefundLineRequest line : request.lines()) {
            requestedBySalesLine.put(line.salesLineNumber(), line);
        }
        for (var receiptLine : receipt.lines()) {
            CheckoutRefundLineRequest requested = requestedBySalesLine.get(receiptLine.salesLineNumber());
            if (requested == null || receiptLine.quantity().compareTo(requested.quantity()) != 0) {
                throw new IllegalArgumentException("Fulfillment receipt quantity differs from the checkout request.");
            }
            fulfillment.inspectReturnLine(actor, entityId, fulfillmentReturnId, receiptLine.lineNumber(),
                    requested.condition(), requested.inspectionNotes());
        }
        receipt = fulfillment.returnDocument(actor, entityId, fulfillmentReturnId);
        if (!"INSPECTED".equals(receipt.status())) {
            throw new IllegalStateException("Fulfillment did not inspect every checkout return line.");
        }
        for (var receiptLine : receipt.lines()) {
            CheckoutRefundLineRequest requested = requestedBySalesLine.get(receiptLine.salesLineNumber());
            if (requested == null || receiptLine.quantity().compareTo(requested.quantity()) != 0
                    || receiptLine.condition() != requested.condition()
                    || !receiptLine.inspectionNotes().equals(requested.inspectionNotes())) {
                throw new IllegalStateException("Inspected Fulfillment evidence differs from the checkout request.");
            }
        }
        return receipt;
    }

    private void validateReturnDisposition(CustomerReturnPostingResult disposition, long entityId,
                                           CheckoutSettlementResult settlement, long salesReturnId,
                                           long fulfillmentReturnId, CheckoutRefundRequest request) {
        if (disposition.entityId() != entityId || disposition.fulfillmentReturnId() != fulfillmentReturnId
                || !disposition.fulfillmentReturnReference().equals(request.fulfillmentReturnReference())
                || disposition.salesReturnId() != salesReturnId
                || !disposition.salesReturnReference().equals(request.salesReturnReference())
                || disposition.salesOrderId() != settlement.salesOrderId()
                || !disposition.salesOrderReference().equals(settlement.salesOrderReference())
                || !disposition.dispositionDate().equals(request.refundDate())
                || disposition.destinationBinId() != request.destinationBinId()
                || !disposition.currency().equals(settlement.currency())) {
            throw new IllegalStateException("Workflow return disposition differs from the settled checkout request.");
        }
    }

    private void validateAllocatedRefund(Actor actor, ReceivableAllocatedPaymentRefund refund,
                                         ReceivableCreditNote credit, LegalEntity entity,
                                         CheckoutSettlementResult settlement,
                                         long salesReturnId, long fulfillmentReturnId,
                                         CheckoutRefundRequest request) {
        if (refund.entityId() != entity.id() || refund.paymentId() != settlement.paymentId()
                || refund.invoiceId() != settlement.invoiceId()
                || !refund.allocationReference().equals(settlement.allocationReference())
                || refund.salesReturnId() != salesReturnId || refund.fulfillmentReturnId() != fulfillmentReturnId
                || !refund.reference().equals(request.refundReference())
                || !refund.creditNoteReference().equals(request.creditNoteReference())
                || !refund.refundDate().equals(request.refundDate()) || !refund.reason().equals(request.reason())
                || refund.amount().signum() <= 0 || !refund.currency().equals(settlement.currency())
                || credit.entityId() != entity.id() || credit.invoiceId() != settlement.invoiceId()
                || !credit.reference().equals(request.creditNoteReference())
                || credit.status() != ReceivableCreditStatus.POSTED
                || !credit.creditDate().equals(request.refundDate())
                || !credit.currency().equals(settlement.currency())
                || credit.grossAmount().compareTo(refund.amount()) != 0
                || credit.journalId() == null || credit.journalId() != refund.creditJournalId()) {
            throw new IllegalStateException("Receivables credit and refund evidence differs from the checkout request.");
        }
        ReceivableInvoice invoice = receivables.invoice(actor, entity.id(), settlement.invoiceId());
        if (invoice.status() != ReceivableInvoiceStatus.POSTED || invoice.salesOrderId() == null
                || invoice.salesOrderId() != settlement.salesOrderId()
                || !invoice.currency().equals(settlement.currency())) {
            throw new IllegalStateException("Receivables invoice no longer matches the checkout settlement.");
        }
        ReceivablePayment payment = receivables.payment(actor, entity.id(), settlement.paymentId());
        if (payment.amount().compareTo(settlement.grossAmount()) != 0
                || !payment.currency().equals(settlement.currency())
                || payment.refundedAmount().compareTo(refund.amount()) < 0) {
            throw new IllegalStateException("Receivables payment evidence differs from the checkout settlement.");
        }
    }

    private String checkoutRefundHash(Actor actor, long entityId, long checkoutId,
                                      CheckoutRefundRequest request) {
        StringBuilder canonical = new StringBuilder();
        appendCanonical(canonical, "CHECKOUT_REFUND_V1");
        appendCanonical(canonical, Long.toString(entityId));
        appendCanonical(canonical, Long.toString(checkoutId));
        appendCanonical(canonical, actor.id());
        appendCanonical(canonical, request.salesReturnReference());
        appendCanonical(canonical, request.salesReturnSourceKey());
        appendCanonical(canonical, request.reason());
        appendCanonical(canonical, request.fulfillmentReturnReference());
        appendCanonical(canonical, request.creditNoteReference());
        appendCanonical(canonical, request.refundReference());
        appendCanonical(canonical, Long.toString(request.destinationBinId()));
        appendCanonical(canonical, request.refundDate().toString());
        appendCanonical(canonical, Integer.toString(request.lines().size()));
        for (CheckoutRefundLineRequest line : request.lines()) {
            appendCanonical(canonical, Integer.toString(line.salesLineNumber()));
            appendCanonical(canonical, decimal(line.quantity()));
            appendCanonical(canonical, line.condition().name());
            appendCanonical(canonical, line.inspectionNotes());
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for checkout refund idempotency.", exception);
        }
    }

    private void appendCanonical(StringBuilder canonical, String value) {
        canonical.append(value.length()).append(':').append(value).append(';');
    }

    private String decimal(BigDecimal value) {
        BigDecimal normalized = value.stripTrailingZeros();
        return normalized.signum() == 0 ? "0" : normalized.toPlainString();
    }

    private String refundAuditDescription(long checkoutId, CheckoutRefundRequest request) {
        return "Storefront checkout " + checkoutId + " return " + request.salesReturnReference()
                + " credited as " + request.creditNoteReference() + " and refunded as " + request.refundReference();
    }

    private void lockSettlement(long entityId, long checkoutId) {
        List<Long> matches = jdbc.query("SELECT checkout_id FROM workflow_checkout_settlement "
                        + "WHERE entity_id = ? AND checkout_id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, checkoutId);
        if (matches.size() != 1) {
            throw new IllegalArgumentException("A settled checkout is required before return and refund.");
        }
    }

    private StoredCheckoutRefund storedCheckoutRefund(long entityId, String refundReference) {
        List<StoredCheckoutRefund> results = jdbc.query("SELECT * FROM workflow_checkout_refund "
                        + "WHERE entity_id = ? AND refund_reference = ?",
                (rs, row) -> {
                    Long returnCogsJournalId = rs.getObject("return_cogs_journal_id", Long.class);
                    CheckoutRefundResult result = new CheckoutRefundResult(rs.getLong("entity_id"),
                            rs.getLong("checkout_id"), rs.getLong("sales_order_id"),
                            rs.getString("sales_order_reference"), rs.getLong("shipment_id"),
                            rs.getString("shipment_reference"), rs.getLong("invoice_id"),
                            rs.getString("invoice_reference"), rs.getLong("payment_id"),
                            rs.getString("payment_reference"), rs.getString("allocation_reference"),
                            rs.getLong("sales_return_id"), rs.getString("sales_return_reference"),
                            rs.getString("sales_return_source_key"), rs.getLong("fulfillment_return_id"),
                            rs.getString("fulfillment_return_reference"), rs.getLong("credit_note_id"),
                            rs.getString("credit_note_reference"), rs.getLong("refund_id"),
                            rs.getString("refund_reference"), rs.getLong("credit_journal_id"),
                            rs.getLong("refund_journal_id"), returnCogsJournalId, rs.getLong("destination_bin_id"),
                            rs.getDate("refund_date").toLocalDate(), rs.getString("currency"),
                            rs.getBigDecimal("refund_amount"), rs.getBigDecimal("inventory_value_restored"),
                            rs.getString("source_actor_id"), rs.getString("processed_by_actor_id"),
                            rs.getInt("source_snapshot_version"), rs.getTimestamp("recorded_at").toInstant());
                    return new StoredCheckoutRefund(result, rs.getString("request_hash"));
                }, entityId, refundReference);
        if (results.size() > 1) throw new IllegalStateException("Checkout refund reference is not unique.");
        return results.isEmpty() ? null : results.getFirst();
    }

    private CheckoutRefundResult exactRefund(StoredCheckoutRefund prior, long entityId, long checkoutId,
                                             String requestHash) {
        if (prior.result().entityId() != entityId || prior.result().checkoutId() != checkoutId
                || !prior.requestHash().equals(requestHash)) {
            throw new IllegalArgumentException("Checkout refund reference already belongs to a different request.");
        }
        return prior.result();
    }

    private void persistCheckoutRefund(CheckoutRefundResult result, String requestHash) {
        jdbc.update("INSERT INTO workflow_checkout_refund (entity_id, refund_reference, checkout_id, "
                        + "sales_order_id, sales_order_reference, shipment_id, shipment_reference, invoice_id, "
                        + "invoice_reference, payment_id, payment_reference, allocation_reference, sales_return_id, "
                        + "sales_return_reference, sales_return_source_key, fulfillment_return_id, "
                        + "fulfillment_return_reference, credit_note_id, credit_note_reference, refund_id, "
                        + "credit_journal_id, refund_journal_id, return_cogs_journal_id, destination_bin_id, "
                        + "refund_date, currency, refund_amount, inventory_value_restored, source_actor_id, "
                        + "processed_by_actor_id, source_snapshot_version, request_hash, recorded_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                result.entityId(), result.refundReference(), result.checkoutId(), result.salesOrderId(),
                result.salesOrderReference(), result.shipmentId(), result.shipmentReference(), result.invoiceId(),
                result.invoiceReference(), result.paymentId(), result.paymentReference(), result.allocationReference(),
                result.salesReturnId(), result.salesReturnReference(), result.salesReturnSourceKey(),
                result.fulfillmentReturnId(), result.fulfillmentReturnReference(), result.creditNoteId(),
                result.creditNoteReference(), result.refundId(), result.creditJournalId(), result.refundJournalId(),
                new SqlParameterValue(Types.BIGINT, result.returnCogsJournalId()), result.destinationBinId(),
                result.refundDate(), result.currency(), result.refundAmount(), result.inventoryValueRestored(),
                result.sourceActorId(), result.processedByActorId(), result.sourceSnapshotVersion(), requestHash,
                Timestamp.from(result.recordedAt()));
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