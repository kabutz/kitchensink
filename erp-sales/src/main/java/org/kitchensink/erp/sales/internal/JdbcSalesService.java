// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingQuoteLine;
import org.kitchensink.erp.pricing.api.PricingQuoteLineRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteRequest;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.quotations.api.AcceptedQuotation;
import org.kitchensink.erp.quotations.api.Quotation;
import org.kitchensink.erp.quotations.api.QuotationConversion;
import org.kitchensink.erp.quotations.api.QuotationConversionLine;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationLine;
import org.kitchensink.erp.quotations.api.QuotationRevision;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.sales.api.SalesBillingLine;
import org.kitchensink.erp.sales.api.SalesBacklogLine;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderRequest;
import org.kitchensink.erp.sales.api.SalesCommission;
import org.kitchensink.erp.sales.api.SalesHistory;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderAddressSnapshot;
import org.kitchensink.erp.sales.api.SalesOrderChannelOrigin;
import org.kitchensink.erp.sales.api.SalesOrderCustomerCancellationLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderDayCount;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderOriginSnapshot;
import org.kitchensink.erp.sales.api.SalesOrderPromiseEvidence;
import org.kitchensink.erp.sales.api.SalesOrderPromiseEvidencePage;
import org.kitchensink.erp.sales.api.SalesOrderPromiseEvidenceType;
import org.kitchensink.erp.sales.api.SalesOrderPromiseLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesOrderSummary;
import org.kitchensink.erp.sales.api.SalesPage;
import org.kitchensink.erp.sales.api.SalesQuoteConversionSummary;
import org.kitchensink.erp.sales.api.SalesQuoteLineRequest;
import org.kitchensink.erp.sales.api.SalesReservation;
import org.kitchensink.erp.sales.api.SalesReturnAuthorization;
import org.kitchensink.erp.sales.api.SalesReturnLine;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesShippingSnapshot;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustment;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentEvent;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentEventPage;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentType;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohort;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohortLine;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohortPage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * JDBC implementation for entity-scoped Sales records and coordinated local inventory effects.
 * All quantity-bearing commands lock the legal entity and affected order before checking
 * reconciliation invariants; cross-module service calls join the caller's transaction.
 */
public final class JdbcSalesService implements SalesService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final int CHECKOUT_SOURCE_VERSION = 1;
    private static final BigDecimal DEFAULT_COMMISSION = new BigDecimal("5.000");
    private static final int MAX_PAGE = 1000;
    private static final int MAX_SIZE = 100;
    private static final int MAX_ORDER_COUNT_RANGE_DAYS = 366;
    private static final Duration PROMISE_EVIDENCE_TOKEN_TTL = Duration.ofMinutes(30);
    private static final String PROMISE_EVIDENCE_ROWS = """
            WITH visible_orders AS (
                SELECT entity_id, id, reference, created_at
                FROM sales_order
                WHERE entity_id = ? AND created_at <= ? AND promise_evidence_watermark <= ?
            ),
            visible_events AS (
                SELECT e.*
                FROM sales_order_commitment_event e
                JOIN visible_orders o ON o.entity_id = e.entity_id AND o.id = e.order_id
                WHERE e.promise_evidence_watermark <= ?
                    AND e.customer_accepted_at <= ? AND e.recorded_at <= ?
            ),
            event_line_rows AS (
                SELECT o.id AS order_id, o.reference AS order_reference, o.created_at AS order_created_at,
                    e.event_type, e.id AS event_id, e.revision_number, e.previous_revision_id,
                    l.line_number, l.sku_id, l.sku_code, l.description,
                    e.customer_accepted_at, e.recorded_at, e.promised_date, e.entity_time_zone, e.effective,
                    l.promised_quantity AS quantity, l.unit_code, l.base_quantity, l.base_unit_code
                FROM visible_events e
                JOIN visible_orders o ON o.entity_id = e.entity_id AND o.id = e.order_id
                JOIN sales_order_commitment_line l
                    ON l.entity_id = e.entity_id AND l.order_id = e.order_id AND l.event_id = e.id
                WHERE e.event_type IN ('PROMISE', 'AMENDMENT')
                UNION ALL
                SELECT o.id AS order_id, o.reference AS order_reference, o.created_at AS order_created_at,
                    e.event_type, e.id AS event_id, e.revision_number, e.previous_revision_id,
                    l.line_number, l.sku_id, l.sku_code, l.description,
                    e.customer_accepted_at, e.recorded_at, e.promised_date, e.entity_time_zone, e.effective,
                    l.cancelled_quantity AS quantity, l.unit_code, l.base_quantity, l.base_unit_code
                FROM visible_events e
                JOIN visible_orders o ON o.entity_id = e.entity_id AND o.id = e.order_id
                JOIN sales_order_customer_cancellation_line l
                    ON l.entity_id = e.entity_id AND l.order_id = e.order_id AND l.event_id = e.id
                WHERE e.event_type = 'CUSTOMER_CANCELLATION'
            ),
            promise_evidence_rows AS (
                SELECT order_id, order_reference, order_created_at, event_type, event_id,
                    revision_number, previous_revision_id, line_number, sku_id, sku_code, description,
                    customer_accepted_at, recorded_at, promised_date, entity_time_zone, effective,
                    quantity, unit_code, base_quantity, base_unit_code
                FROM event_line_rows
                UNION ALL
                SELECT o.id AS order_id, o.reference AS order_reference, o.created_at AS order_created_at,
                    'NO_PROMISE' AS event_type, CAST(NULL AS BIGINT) AS event_id,
                    CAST(NULL AS INTEGER) AS revision_number, CAST(NULL AS BIGINT) AS previous_revision_id,
                    CAST(NULL AS INTEGER) AS line_number, CAST(NULL AS BIGINT) AS sku_id,
                    CAST(NULL AS VARCHAR(60)) AS sku_code, CAST(NULL AS VARCHAR(160)) AS description,
                    CAST(NULL AS TIMESTAMP WITH TIME ZONE) AS customer_accepted_at,
                    CAST(NULL AS TIMESTAMP WITH TIME ZONE) AS recorded_at,
                    CAST(NULL AS DATE) AS promised_date, CAST(NULL AS VARCHAR(60)) AS entity_time_zone,
                    CAST(NULL AS BOOLEAN) AS effective, CAST(NULL AS DECIMAL(19, 6)) AS quantity,
                    CAST(NULL AS VARCHAR(20)) AS unit_code, CAST(NULL AS DECIMAL(19, 6)) AS base_quantity,
                    CAST(NULL AS VARCHAR(20)) AS base_unit_code
                FROM visible_orders o
                WHERE NOT EXISTS (
                    SELECT 1 FROM visible_events e WHERE e.entity_id = o.entity_id AND e.order_id = o.id
                )
            )
            """;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final InventoryService inventory;
    private final QuotationService quotations;
    private final Clock clock;

    /**
     * Creates the JDBC service with public contracts for all cross-module operations.
     * @param jdbc transaction-aware SQL access
     * @param platform entity authorization and shared audit
     * @param crm customer identity and credit review
     * @param catalog sellable SKU identity
     * @param pricing order-time commercial and tax snapshots
     * @param inventory order-linked stock reservations and issues
     * @param quotations accepted quotation conversion eligibility
     * @param clock deterministic local business dates
     */
    public JdbcSalesService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                            CatalogService catalog, PricingService pricing, InventoryService inventory,
                            QuotationService quotations, Clock clock) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.inventory = inventory;
        this.quotations = quotations;
        this.clock = clock;
    }

    @Override
    public BigDecimal commissionRate(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return configuredCommissionRate(entityId);
    }

    @Override
    @Transactional
    public void configureCommissionRate(Actor actor, long entityId, BigDecimal ratePercent) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        BigDecimal rate = percent(ratePercent, "commission rate", new BigDecimal("30"));
        if (configuredCommissionRate(entityId).compareTo(rate) == 0) {
            return;
        }
        jdbc.update("MERGE INTO sales_settings (entity_id, commission_rate, changed_by, changed_at) "
                        + "KEY (entity_id) VALUES (?, ?, ?, CURRENT_TIMESTAMP)",
                entityId, rate, actor.id());
        audit(actor, "Sales commission estimate rate changed for entity " + entityId);
    }

    @Override
    @Transactional
    public long createOrder(Actor actor, long entityId, String reference, long accountId, long priceBookId,
                            LocalDate orderDate, String countryCode, List<SalesOrderLineRequest> requestedLines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 40, "sales order reference");
        LocalDate date = requiredDate(orderDate, "order date");
        String country = country(countryCode);
        List<SalesOrderLineRequest> lines = directLines(requestedLines);
        String hash = payloadHash("DIRECT|" + accountId + "|" + priceBookId + "|" + date + "|" + country
                + "|" + lines.stream().map(line -> line.skuId() + ":" + decimal(line.quantity()) + ":"
                + decimal(line.negotiatedUnitPrice()) + ":" + optionalText(line.negotiationReason())).toList());
        Long existing = existingOrderId(entityId, ref, hash, "DIRECT");
        if (existing != null) {
            return existing;
        }
        CrmAccount account = customer(actor, entityId, accountId);
        PricingPriceBook book = pricing.priceBook(actor, entityId, priceBookId);
        if (book.customerAccountId() != null && book.customerAccountId() != accountId) {
            throw new IllegalArgumentException("The selected price book belongs to another customer.");
        }
        List<PricingQuoteLineRequest> priceRequests = new ArrayList<>();
        for (SalesOrderLineRequest line : lines) {
            CatalogSku sku = sellableSku(actor, entityId, line.skuId());
            priceRequests.add(new PricingQuoteLineRequest(sku.id(), line.quantity()));
        }
        var result = pricing.simulate(actor, entityId, new PricingQuoteRequest(priceBookId, accountId,
                priceRequests, null, book.currency(), country, date));
        Map<Long, PricingQuoteLine> pricedBySku = new HashMap<>();
        for (PricingQuoteLine priced : result.lines()) {
            pricedBySku.put(priced.skuId(), priced);
        }
        long orderId = createHeader(actor, entityId, ref, hash, account, book.currency(), date, priceBookId,
                "DIRECT", null, null, null, lines.size());
        int lineNumber = 0;
        for (SalesOrderLineRequest request : lines) {
            CatalogSku sku = sellableSku(actor, entityId, request.skuId());
            PricingQuoteLine price = pricedBySku.get(request.skuId());
            if (price == null) {
                throw new IllegalStateException("Pricing did not return a requested SKU.");
            }
            PricingTaxRule taxRule = pricing.taxRule(actor, entityId, price.taxCategory(), date);
            if (taxRule == null) {
                throw new IllegalArgumentException("No effective tax rule exists for " + price.taxCategory() + ".");
            }
            LineAmounts amounts;
            String source;
            String reason = null;
            BigDecimal unitPrice;
            if (request.negotiatedUnitPrice() == null) {
                amounts = new LineAmounts(price.subtotal(), price.discount(), price.netAmount(),
                        price.taxAmount(), price.grossAmount());
                unitPrice = price.effectiveUnitPrice();
                source = "PRICING";
            } else {
                unitPrice = nonNegative(request.negotiatedUnitPrice(), "negotiated unit price");
                reason = required(request.negotiationReason(), 240, "negotiation reason");
                amounts = negotiatedAmounts(request.quantity(), unitPrice,
                        taxRule.ratePercent(), taxRule.inclusive());
                source = "NEGOTIATED";
            }
            insertLine(entityId, orderId, ++lineNumber, sku, request.quantity(), request.quantity(),
                    unitPrice, amounts, price.taxCategory(), taxRule.ratePercent(), taxRule.inclusive(),
                    source, reason, null);
        }
        recalculateCommission(entityId, orderId);
        audit(actor, "Sales order draft created: " + ref);
        appendOrderHistory(actor, entityId, orderId, null, SalesOrderStatus.DRAFT,
                "Direct order draft created.");
        return orderId;
    }

    @Override
    @Transactional
    public long createOrderFromQuote(Actor actor, long entityId, String reference, long quotationId,
                                    LocalDate orderDate, List<SalesQuoteLineRequest> requestedLines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 30, "sales order reference");
        LocalDate date = requiredDate(orderDate, "order date");
        List<SalesQuoteLineRequest> lines = quoteLines(requestedLines);
        String hash = payloadHash("QUOTE|" + quotationId + "|" + date + "|"
                + lines.stream().map(line -> line.lineNumber() + ":" + decimal(line.quantity())).toList());
        Long existing = existingOrderId(entityId, ref, hash, "QUOTE");
        if (existing != null) {
            return existing;
        }
        Quotation quote = quotations.quote(actor, entityId, quotationId);
        if (quote.status() != QuotationStatus.ACCEPTED) {
            throw new IllegalArgumentException("Only an accepted quotation can create a sales order.");
        }
        QuotationRevision revision = quotations.revision(actor, entityId, quotationId, quote.currentRevision());
        List<QuotationLine> quoteLines = quotations.lines(actor, entityId, quotationId, quote.currentRevision());
        Map<Integer, QuotationLine> snapshots = new HashMap<>();
        quoteLines.forEach(line -> snapshots.put(line.lineNumber(), line));
        Map<Integer, QuotationConversionLine> accepted = new HashMap<>();
        quotations.acceptedLines(actor, entityId, quotationId).forEach(line -> accepted.put(line.lineNumber(), line));
        for (SalesQuoteLineRequest line : lines) {
            QuotationConversionLine acceptedLine = accepted.get(line.lineNumber());
            if (acceptedLine == null || line.quantity().compareTo(acceptedLine.quantity()) > 0) {
                throw new IllegalArgumentException("Requested order quantity exceeds the accepted quotation line.");
            }
        }
        List<QuotationConversionLineRequest> conversionRequests = lines.stream()
                .map(line -> new QuotationConversionLineRequest(line.lineNumber(), line.quantity())).toList();
        QuotationConversion conversion = quotations.recordConversion(actor, entityId, quotationId,
                "SO-" + ref, conversionRequests);
        CrmAccount account = customer(actor, entityId, quote.accountId());
        long orderId = createHeader(actor, entityId, ref, hash, account, revision.currency(), date,
                revision.priceBookId(), "QUOTE", quotationId, quote.currentRevision(), conversion.id(),
                conversion.lines().size());
        int lineNumber = 0;
        for (QuotationConversionLine converted : conversion.lines()) {
            QuotationLine snapshot = snapshots.get(converted.lineNumber());
            QuotationConversionLine acceptedLine = accepted.get(converted.lineNumber());
            if (snapshot == null || acceptedLine == null) {
                throw new IllegalStateException("Accepted quotation line snapshots are incomplete.");
            }
            CatalogSku sku = catalog.sku(actor, entityId, snapshot.skuId());
            BigDecimal fraction = converted.quantity().divide(acceptedLine.quantity(), MathContext.DECIMAL128);
            BigDecimal subtotal = money(snapshot.subtotal().multiply(fraction));
            BigDecimal discount = money(snapshot.discount().multiply(fraction));
            BigDecimal net = money(snapshot.netAmount().multiply(fraction));
            BigDecimal gross = money(converted.grossAmount());
            BigDecimal tax = gross.subtract(net).setScale(2, RoundingMode.HALF_UP);
            BigDecimal rate = derivedTaxRate(net, tax);
            insertLine(entityId, orderId, ++lineNumber, sku, acceptedLine.quantity(), converted.quantity(),
                    converted.unitPrice(), new LineAmounts(subtotal, discount, net, tax, gross),
                    snapshot.taxCategory(), rate, snapshot.taxInclusive(), "QUOTE", null,
                    converted.lineNumber());
        }
        recalculateCommission(entityId, orderId);
        audit(actor, "Sales order draft created from quotation: " + ref);
        appendOrderHistory(actor, entityId, orderId, null, SalesOrderStatus.DRAFT,
                "Accepted quotation conversion " + conversion.reference() + " recorded.");
        return orderId;
    }

    @Override
    @Transactional
    public long createOrderFromCheckout(Actor actor, long entityId, String orderReference,
                                        SalesCheckoutOrderRequest request) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String reference = code(orderReference, 30, "sales order reference");
        SalesCheckoutOrderRequest source = checkoutSourceRequest(actor, request);
        String hash = checkoutPayloadHash(reference, source);
        CheckoutOrder prior = existingCheckoutOrder(entityId, source.sourceCheckoutId());
        if (prior != null) {
            if (prior.reference().equals(reference) && prior.payloadHash().equals(hash)) {
                return prior.orderId();
            }
            throw new IllegalArgumentException("Checkout source was already used with a different order payload.");
        }
        Long existing = existingOrderId(entityId, reference, hash, "CHECKOUT");
        if (existing != null) {
            throw new IllegalStateException("Checkout order is missing its persisted source snapshot.");
        }

        String entityCurrency = checkoutCurrency(platform.legalEntity(actor, entityId).currency(),
                "entity functional currency");
        if (!source.currency().equals(entityCurrency) || !source.functionalCurrency().equals(entityCurrency)) {
            throw new IllegalArgumentException("Checkout target and functional currencies must match the entity.");
        }
        CrmAccount account = customer(actor, entityId, source.accountId());
        if (account.creditStatus() != CreditStatus.APPROVED) {
            throw new IllegalArgumentException("CRM credit must be APPROVED before a checkout order can reserve stock.");
        }
        PricingPriceBook book = pricing.priceBook(actor, entityId, source.priceBookId());
        if (!book.currency().equals(source.sourceCurrency())
                || book.customerAccountId() != null && book.customerAccountId() != source.accountId()) {
            throw new IllegalArgumentException("Checkout source price book does not match its captured customer/currency.");
        }

        List<CatalogSku> skus = new ArrayList<>();
        for (SalesCheckoutOrderLineRequest line : source.lines()) {
            CatalogSku sku = sellableSku(actor, entityId, line.skuId());
            if (!sku.sku().equals(line.skuCode()) || !sku.unitCode().equals(line.unitCode())) {
                throw new IllegalArgumentException("Checkout SKU code or base unit no longer matches the source.");
            }
            skus.add(sku);
        }

        long orderId = createHeader(actor, entityId, reference, hash, account, source.accountReference(),
                source.accountName(), source.currency(), source.pricedOn(), source.priceBookId(),
                "CHECKOUT", null, null, null, source.lines().size());
        for (int index = 0; index < source.lines().size(); index++) {
            SalesCheckoutOrderLineRequest line = source.lines().get(index);
            LineAmounts amounts = new LineAmounts(line.targetSubtotal(), line.targetDiscount(),
                    line.netAmount(), line.taxAmount(), line.grossAmount());
            insertCheckoutOrderLine(entityId, orderId, skus.get(index), line, amounts);
        }
        insertCheckoutSource(entityId, orderId, source);
        insertCheckoutSourceLines(entityId, orderId, source.lines());
        recalculateCommission(entityId, orderId);
        audit(actor, "Sales order draft created from checkout: " + reference);
        appendOrderHistory(actor, entityId, orderId, null, SalesOrderStatus.DRAFT,
                "Checkout source " + source.sourceCheckoutId() + " snapshot version "
                        + source.sourceSnapshotVersion() + " captured.");
        submitOrder(actor, entityId, orderId);
        LocalDate reservedOn = LocalDate.now(clock);
        for (SalesCheckoutOrderLineRequest line : source.lines()) {
            reserveLine(actor, entityId, orderId, line.lineNumber(),
                    "CHECKOUT-" + source.sourceCheckoutId() + "-" + line.lineNumber(),
                    line.quantity(), reservedOn, null, null);
        }
        return orderId;
    }

    @Override
    public SalesOrder order(Actor actor, long entityId, long orderId) {
        authorizeRead(actor, entityId);
        OrderHeader header = header(entityId, orderId);
        List<SalesOrderLine> lines = jdbc.query("SELECT * FROM sales_order_line WHERE entity_id = ? "
                        + "AND order_id = ? ORDER BY line_number",
                (rs, row) -> lineRow(rs), entityId, orderId);
        BigDecimal net = sum(lines, SalesOrderLine::netAmount);
        BigDecimal tax = sum(lines, SalesOrderLine::taxAmount);
        BigDecimal gross = sum(lines, SalesOrderLine::grossAmount);
        return new SalesOrder(header.id(), header.entityId(), header.reference(), header.accountId(),
                header.accountName(), header.status(), header.currency(), header.orderDate(),
                header.priceBookId(), header.quotationId(), header.quotationRevision(),
                header.quotationConversionId(), header.creditStatus(), header.holdReason(), header.salesRepId(),
                header.commissionRate(), header.commissionEstimate(), net, tax, gross, header.createdAt(), lines);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<SalesOrderOriginSnapshot> orderOriginSnapshots(Actor actor, long entityId, List<Long> orderIds) {
        authorizeRead(actor, entityId);
        if (orderIds == null || orderIds.size() > MAX_SIZE) {
            throw new IllegalArgumentException("Provide at most 100 Sales order IDs.");
        }
        List<Long> requestedIds = new ArrayList<>(orderIds);
        Set<Long> uniqueIds = new HashSet<>();
        for (Long orderId : requestedIds) {
            if (orderId == null || orderId < 1 || !uniqueIds.add(orderId)) {
                throw new IllegalArgumentException("Sales order IDs must be positive and unique.");
            }
        }
        if (requestedIds.isEmpty()) {
            return List.of();
        }
        List<Object> arguments = new ArrayList<>(requestedIds.size() + 1);
        arguments.add(entityId);
        arguments.addAll(requestedIds);
        return List.copyOf(jdbc.query("SELECT o.id, o.channel_origin, o.first_submitted_at FROM sales_order o "
                        + "WHERE o.entity_id = ? AND o.id IN (" + placeholders(requestedIds.size()) + ") "
                        + "ORDER BY o.id",
                (rs, row) -> {
                    Timestamp firstSubmittedAt = rs.getTimestamp("first_submitted_at");
                    return new SalesOrderOriginSnapshot(rs.getLong("id"),
                            SalesOrderChannelOrigin.valueOf(rs.getString("channel_origin")),
                            firstSubmittedAt == null ? null : firstSubmittedAt.toInstant());
                }, arguments.toArray()));
    }

    @Override
    public SalesPage<SalesOrder> searchOrders(Actor actor, long entityId, String text,
                                               SalesOrderStatus status, int page, int size) {
        return searchOrders(actor, entityId, text, status, "created", "desc", page, size);
    }

    @Override
    public SalesPage<SalesOrder> searchOrders(Actor actor, long entityId, String text, SalesOrderStatus status,
                                               String sort, String direction, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String orderColumn = switch (sort == null ? "" : sort) {
            case "reference" -> "o.reference";
            case "date" -> "o.order_date";
            case "customer" -> "o.account_name";
            case "status" -> "o.status";
            case "total" -> "(SELECT SUM(sorted_line.net_amount) FROM sales_order_line sorted_line "
                    + "WHERE sorted_line.entity_id = o.entity_id AND sorted_line.order_id = o.id)";
            case "created" -> "o.created_at";
            default -> throw new IllegalArgumentException("Unsupported sales-order sort column.");
        };
        String orderDirection = switch (direction == null ? "" : direction) {
            case "asc" -> "ASC";
            case "desc" -> "DESC";
            default -> throw new IllegalArgumentException("Sales-order sort direction must be asc or desc.");
        };
        String term = text == null ? "" : text.trim();
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order o WHERE o.entity_id = ? "
                        + "AND (? IS NULL OR o.status = ?) AND (LOCATE(LOWER(?), LOWER(o.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(o.account_name)) > 0 OR EXISTS (SELECT 1 "
                        + "FROM sales_order_line l WHERE l.entity_id = o.entity_id AND l.order_id = o.id "
                        + "AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0))",
                Long.class, entityId, status == null ? null : status.name(),
                status == null ? null : status.name(), term, term, term);
        List<Long> ids = jdbc.queryForList("SELECT o.id FROM sales_order o WHERE o.entity_id = ? "
                        + "AND (? IS NULL OR o.status = ?) AND (LOCATE(LOWER(?), LOWER(o.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(o.account_name)) > 0 OR EXISTS (SELECT 1 "
                        + "FROM sales_order_line l WHERE l.entity_id = o.entity_id AND l.order_id = o.id "
                        + "AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)) ORDER BY " + orderColumn + " "
                        + orderDirection + ", o.id DESC "
                        + "LIMIT ? OFFSET ?",
                Long.class, entityId, status == null ? null : status.name(),
                status == null ? null : status.name(), term, term, term, size + 1, (long) page * size);
        return orderPage(actor, entityId, ids, total == null ? 0 : total, page, size);
    }

    @Override
    public List<SalesOrderSummary> openOrderSummary(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return jdbc.query("SELECT order_totals.currency, COUNT(*) AS order_count, "
                        + "SUM(order_totals.net_amount) AS net_amount FROM ("
                        + "SELECT o.id, o.currency, SUM(l.net_amount) AS net_amount "
                        + "FROM sales_order o JOIN sales_order_line l ON l.entity_id = o.entity_id "
                        + "AND l.order_id = o.id WHERE o.entity_id = ? AND o.status IN (?, ?, ?, ?, ?) "
                        + "GROUP BY o.entity_id, o.id, o.currency) order_totals "
                        + "GROUP BY order_totals.currency ORDER BY order_totals.currency",
                (rs, row) -> new SalesOrderSummary(rs.getString("currency"), rs.getLong("order_count"),
                        rs.getBigDecimal("net_amount")),
                entityId, SalesOrderStatus.ON_HOLD.name(), SalesOrderStatus.OPEN.name(),
                SalesOrderStatus.PARTIALLY_RESERVED.name(), SalesOrderStatus.READY_TO_FULFILL.name(),
                SalesOrderStatus.PARTIALLY_FULFILLED.name());
    }

    @Override
    public List<SalesOrderDayCount> orderCountByDay(Actor actor, long entityId, LocalDate from, LocalDate to) {
        authorizeRead(actor, entityId);
        long rangeDays = validateOrderCountRange(from, to);
        List<SalesOrderDayCount> persistedCounts = jdbc.query("SELECT order_date, COUNT(*) AS order_count "
                        + "FROM sales_order WHERE entity_id = ? AND order_date BETWEEN ? AND ? "
                        + "AND status NOT IN (?, ?) GROUP BY order_date ORDER BY order_date",
                (rs, row) -> new SalesOrderDayCount(rs.getDate("order_date").toLocalDate(),
                        rs.getLong("order_count")),
                entityId, from, to, SalesOrderStatus.DRAFT.name(), SalesOrderStatus.CANCELLED.name());
        Map<LocalDate, Long> countsByDay = new HashMap<>();
        for (SalesOrderDayCount persistedCount : persistedCounts) {
            countsByDay.put(persistedCount.day(), persistedCount.orderCount());
        }
        List<SalesOrderDayCount> dailyCounts = new ArrayList<>((int) rangeDays);
        for (long offset = 0; offset < rangeDays; offset++) {
            LocalDate day = from.plusDays(offset);
            dailyCounts.add(new SalesOrderDayCount(day, countsByDay.getOrDefault(day, 0L)));
        }
        return List.copyOf(dailyCounts);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<SalesQuoteConversionSummary> quoteConversionSummary(Actor actor, long entityId,
                                                                     List<AcceptedQuotation> acceptedQuotes,
                                                                     Instant asOf) {
        authorizeRead(actor, entityId);
        if (acceptedQuotes == null || acceptedQuotes.size() > MAX_SIZE || asOf == null) {
            throw new IllegalArgumentException("A conversion summary needs a cutoff and no more than 100 quotes.");
        }
        Set<Long> quoteIds = new HashSet<>();
        List<Instant> windowEnds = new ArrayList<>(acceptedQuotes.size());
        for (AcceptedQuotation acceptedQuote : acceptedQuotes) {
            Instant windowEnd = quoteObservationWindowEnd(acceptedQuote);
            if (!quoteIds.add(acceptedQuote.quoteId())) {
                throw new IllegalArgumentException("A conversion summary can include each quote only once.");
            }
            windowEnds.add(windowEnd);
        }
        if (acceptedQuotes.isEmpty()) {
            return List.of();
        }

        StringBuilder query = new StringBuilder();
        List<Object> arguments = new ArrayList<>(acceptedQuotes.size() * 6);
        for (int index = 0; index < acceptedQuotes.size(); index++) {
            if (index > 0) {
                query.append(" UNION ALL ");
            }
            AcceptedQuotation acceptedQuote = acceptedQuotes.get(index);
            query.append("SELECT ").append(index).append(" AS input_order, EXISTS (SELECT 1 FROM sales_order o ")
                    .append("WHERE o.entity_id = ? AND o.source_type = 'QUOTE' AND o.quotation_id = ? ")
                    .append("AND o.quotation_revision = ? AND o.quotation_conversion_id IS NOT NULL ")
                    .append("AND o.created_at >= ? AND o.created_at < ? AND o.created_at <= ?) AS has_order");
            arguments.add(entityId);
            arguments.add(acceptedQuote.quoteId());
            arguments.add(acceptedQuote.revisionNumber());
            arguments.add(acceptedQuote.acceptedAt().atOffset(ZoneOffset.UTC));
            arguments.add(windowEnds.get(index).atOffset(ZoneOffset.UTC));
            arguments.add(asOf.atOffset(ZoneOffset.UTC));
        }
        query.append(" ORDER BY input_order");
        List<Boolean> matches = jdbc.query(query.toString(),
                (rs, row) -> rs.getBoolean("has_order"), arguments.toArray());
        if (matches.size() != acceptedQuotes.size()) {
            throw new IllegalStateException("Sales did not return one conversion result per accepted quote.");
        }
        List<SalesQuoteConversionSummary> summaries = new ArrayList<>(acceptedQuotes.size());
        for (int index = 0; index < acceptedQuotes.size(); index++) {
            AcceptedQuotation acceptedQuote = acceptedQuotes.get(index);
            summaries.add(new SalesQuoteConversionSummary(acceptedQuote.quoteId(),
                    acceptedQuote.revisionNumber(), acceptedQuote.acceptedAt(), matches.get(index)));
        }
        return List.copyOf(summaries);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SalesPage<SalesOrder> quoteConversionOrders(Actor actor, long entityId,
                                                        AcceptedQuotation acceptedQuote, Instant asOf,
                                                        int page, int size) {
        authorizeRead(actor, entityId);
        Instant windowEnd = quoteObservationWindowEnd(acceptedQuote);
        if (asOf == null) {
            throw new IllegalArgumentException("Conversion-order observation cutoff is required.");
        }
        validateSearch(null, page, size);
        String matchingOrders = "FROM sales_order o WHERE o.entity_id = ? AND o.source_type = 'QUOTE' "
                + "AND o.quotation_id = ? AND o.quotation_revision = ? "
                + "AND o.quotation_conversion_id IS NOT NULL AND o.created_at >= ? "
                + "AND o.created_at < ? AND o.created_at <= ?";
        List<Object> filterArguments = List.of(entityId, acceptedQuote.quoteId(), acceptedQuote.revisionNumber(),
                acceptedQuote.acceptedAt().atOffset(ZoneOffset.UTC), windowEnd.atOffset(ZoneOffset.UTC),
                asOf.atOffset(ZoneOffset.UTC));
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + matchingOrders, Long.class,
                filterArguments.toArray());
        List<Object> pageArguments = new ArrayList<>(filterArguments);
        pageArguments.add(size + 1);
        pageArguments.add((long) page * size);
        List<Long> ids = jdbc.queryForList("SELECT o.id " + matchingOrders
                        + " ORDER BY o.created_at ASC, o.id ASC LIMIT ? OFFSET ?",
                Long.class, pageArguments.toArray());
        return orderPage(actor, entityId, ids, total == null ? 0 : total, page, size);
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public SalesOrderPromiseEvidencePage searchOrderPromiseEvidence(Actor actor, long entityId, Instant asOf,
                                                                     String snapshotToken, int page, int size) {
        authorizeRead(actor, entityId);
        OffsetDateTime cutoff = promiseEvidenceCutoff(asOf);
        validateSearch(null, page, size);
        if (snapshotToken == null && page != 0) {
            throw new IllegalArgumentException("The first promise-evidence snapshot page must be page zero.");
        }
        PromiseEvidenceSnapshot snapshot = promiseEvidenceSnapshot(actor, entityId, cutoff, snapshotToken);
        List<Object> arguments = List.of(entityId, cutoff, snapshot.watermark(), snapshot.watermark(), cutoff, cutoff);
        Long total = jdbc.queryForObject(PROMISE_EVIDENCE_ROWS + "SELECT COUNT(*) FROM promise_evidence_rows",
                Long.class, arguments.toArray());
        List<Object> pageArguments = new ArrayList<>(arguments);
        pageArguments.add(size);
        pageArguments.add((long) page * size);
        List<SalesOrderPromiseEvidence> entries = jdbc.query(PROMISE_EVIDENCE_ROWS
                        + "SELECT * FROM promise_evidence_rows ORDER BY order_id, COALESCE(event_id, 0), "
                        + "COALESCE(line_number, 0) LIMIT ? OFFSET ?",
                this::promiseEvidenceRow, pageArguments.toArray());
        long matching = total == null ? 0 : total;
        return new SalesOrderPromiseEvidencePage(entries, asOf, snapshot.watermark(), snapshot.token(),
                page, size, matching, (long) (page + 1) * size < matching);
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public SalesSubmittedOrderCohortPage searchSubmittedOrderCohort(Actor actor, long entityId,
                                                                     LocalDate startsOn, LocalDate endsOn,
                                                                     Instant generatedAt, String snapshotToken,
                                                                     int page, int size) {
        authorizeRead(actor, entityId);
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may read submitted Sales order cohorts.");
        }
        LocalDate firstDate = requiredDate(startsOn, "submitted-order cohort start date");
        LocalDate lastDate = requiredDate(endsOn, "submitted-order cohort end date");
        if (lastDate.isBefore(firstDate)) {
            throw new IllegalArgumentException("Submitted-order cohort end date must not precede its start date.");
        }
        validateSearch(null, page, size);
        if (snapshotToken == null && page != 0) {
            throw new IllegalArgumentException("The first submitted-order cohort page must be page zero.");
        }
        OffsetDateTime cutoff = submittedCohortCutoff(generatedAt);
        if (generatedAt.isAfter(clock.instant())) {
            throw new IllegalArgumentException("Submitted-order cohort cutoff cannot be in the future.");
        }
        String entityTimeZone = platform.entityTimeZone(actor, entityId);
        ZoneId zone;
        try {
            zone = ZoneId.of(entityTimeZone);
            if (lastDate.isAfter(generatedAt.atZone(zone).toLocalDate())) {
                throw new IllegalArgumentException("Submitted-order cohort end date cannot be after its cutoff date.");
            }
            if (ChronoUnit.DAYS.between(firstDate, lastDate) >= MAX_ORDER_COUNT_RANGE_DAYS) {
                throw new IllegalArgumentException("Submitted-order cohort range cannot exceed 366 days.");
            }
        } catch (DateTimeException | ArithmeticException ex) {
            throw new IllegalArgumentException("Submitted-order cohort dates or entity time zone are invalid.", ex);
        }
        OffsetDateTime fromInclusive;
        OffsetDateTime toExclusive;
        try {
            fromInclusive = firstDate.atStartOfDay(zone).toInstant().atOffset(ZoneOffset.UTC);
            toExclusive = lastDate.plusDays(1).atStartOfDay(zone).toInstant().atOffset(ZoneOffset.UTC);
        } catch (DateTimeException | ArithmeticException ex) {
            throw new IllegalArgumentException("Submitted-order cohort date range is out of bounds.", ex);
        }
        SubmittedOrderCohortSnapshot snapshot = submittedOrderCohortSnapshot(actor, entityId, firstDate, lastDate,
                entityTimeZone, cutoff, snapshotToken);
        String matchingOrders = " FROM sales_order o WHERE o.entity_id = ? AND o.first_submitted_at >= ? "
                + "AND o.first_submitted_at < ? AND o.first_submitted_at <= ? "
                + "AND o.first_submission_watermark <= ?";
        Object[] filterArguments = {entityId, fromInclusive, toExclusive, cutoff, snapshot.watermark()};
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + matchingOrders, Long.class, filterArguments);
        List<Object> pageArguments = new ArrayList<>(List.of(snapshot.watermark(), cutoff, entityId, fromInclusive,
                toExclusive, cutoff, snapshot.watermark()));
        pageArguments.add(size + 1);
        pageArguments.add((long) page * size);
        List<SubmittedOrderCohortHeader> headers = jdbc.query("SELECT o.id, o.reference, o.account_id, "
                        + "o.account_reference, o.account_name, o.currency, o.order_date, o.first_submitted_at, "
                        + "o.channel_origin, COALESCE((SELECT h.to_status FROM sales_order_history h "
                        + "WHERE h.entity_id = o.entity_id AND h.order_id = o.id "
                        + "AND h.cohort_watermark <= ? AND h.cohort_event_at <= ? "
                        + "ORDER BY h.cohort_watermark DESC, h.id DESC LIMIT 1), o.status) AS cohort_status "
                        + matchingOrders + " ORDER BY o.first_submitted_at, o.id LIMIT ? OFFSET ?",
                (rs, row) -> new SubmittedOrderCohortHeader(rs.getLong("id"), rs.getString("reference"),
                        rs.getLong("account_id"), rs.getString("account_reference"), rs.getString("account_name"),
                        rs.getString("currency"), rs.getDate("order_date").toLocalDate(),
                        rs.getTimestamp("first_submitted_at").toInstant(),
                        SalesOrderChannelOrigin.valueOf(rs.getString("channel_origin")),
                        SalesOrderStatus.valueOf(rs.getString("cohort_status"))), pageArguments.toArray());
        List<SubmittedOrderCohortHeader> pageHeaders = headers.subList(0, Math.min(size, headers.size()));
        List<SalesSubmittedOrderCohort> entries = submittedOrderCohortEntries(entityId, pageHeaders, cutoff, snapshot);
        long matching = total == null ? 0 : total;
        return new SalesSubmittedOrderCohortPage(entries, firstDate, lastDate, entityTimeZone, generatedAt,
                snapshot.watermark(), snapshot.token(), page, size, matching,
                page < MAX_PAGE && (long) (page + 1) * size < matching);
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public SalesSubmittedOrderAdjustmentEventPage searchSubmittedOrderAdjustmentEvents(
            Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn, Instant generatedAt,
            String snapshotToken, int page, int size) {
        authorizeRead(actor, entityId);
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may read submitted Sales adjustment events.");
        }
        LocalDate firstDate = requiredDate(startsOn, "adjustment-event start date");
        LocalDate lastDate = requiredDate(endsOn, "adjustment-event end date");
        if (lastDate.isBefore(firstDate)) {
            throw new IllegalArgumentException("Adjustment-event end date must not precede its start date.");
        }
        validateSearch(null, page, size);
        if (snapshotToken == null && page != 0) {
            throw new IllegalArgumentException("The first adjustment-event page must be page zero.");
        }
        OffsetDateTime cutoff = submittedCohortCutoff(generatedAt);
        if (generatedAt.isAfter(clock.instant())) {
            throw new IllegalArgumentException("Adjustment-event cutoff cannot be in the future.");
        }
        String entityTimeZone = platform.entityTimeZone(actor, entityId);
        ZoneId zone;
        try {
            zone = ZoneId.of(entityTimeZone);
            if (lastDate.isAfter(generatedAt.atZone(zone).toLocalDate())) {
                throw new IllegalArgumentException("Adjustment-event end date cannot be after its cutoff date.");
            }
            if (ChronoUnit.DAYS.between(firstDate, lastDate) >= MAX_ORDER_COUNT_RANGE_DAYS) {
                throw new IllegalArgumentException("Adjustment-event range cannot exceed 366 days.");
            }
        } catch (DateTimeException | ArithmeticException ex) {
            throw new IllegalArgumentException("Adjustment-event dates or entity time zone are invalid.", ex);
        }
        OffsetDateTime fromInclusive;
        OffsetDateTime toExclusive;
        try {
            fromInclusive = firstDate.atStartOfDay(zone).toInstant().atOffset(ZoneOffset.UTC);
            toExclusive = lastDate.plusDays(1).atStartOfDay(zone).toInstant().atOffset(ZoneOffset.UTC);
        } catch (DateTimeException | ArithmeticException ex) {
            throw new IllegalArgumentException("Adjustment-event date range is out of bounds.", ex);
        }
        SubmittedOrderCohortSnapshot snapshot = submittedOrderCohortSnapshot(actor, entityId, firstDate, lastDate,
                entityTimeZone, cutoff, snapshotToken);

        String matchingEvents = """
                FROM (
                    SELECT o.id AS order_id, o.reference AS order_reference, o.account_id, o.account_reference,
                        o.account_name, o.currency, o.channel_origin, l.sku_id, l.sku_code, l.description,
                        l.unit_code, a.id AS event_id, 'AMENDMENT' AS event_type,
                        a.cohort_event_at AS occurred_at, l.line_number,
                        a.new_quantity - a.prior_quantity AS quantity_delta,
                        a.new_net - a.prior_net AS net_amount_delta
                    FROM sales_order_amendment a
                    JOIN sales_order o ON o.entity_id = a.entity_id AND o.id = a.order_id
                    JOIN sales_order_line l ON l.entity_id = a.entity_id AND l.order_id = a.order_id
                        AND l.line_number = a.line_number
                    WHERE a.entity_id = ? AND a.cohort_event_at >= ? AND a.cohort_event_at < ?
                        AND a.cohort_event_at <= ? AND a.cohort_watermark <= ?
                        AND o.first_submitted_at IS NOT NULL
                        AND ((o.first_submission_watermark = 0 AND a.cohort_event_at > o.first_submitted_at)
                            OR (o.first_submission_watermark > 0
                                AND a.cohort_watermark > o.first_submission_watermark))
                    UNION ALL
                    SELECT o.id AS order_id, o.reference AS order_reference, o.account_id, o.account_reference,
                        o.account_name, o.currency, o.channel_origin, l.sku_id, l.sku_code, l.description,
                        l.unit_code, e.id AS event_id, 'CUSTOMER_CANCELLATION' AS event_type,
                        e.recorded_at AS occurred_at, l.line_number, -l.cancelled_quantity AS quantity_delta,
                        l.net_amount_delta
                    FROM sales_order_commitment_event e
                    JOIN sales_order_customer_cancellation_line l
                        ON l.entity_id = e.entity_id AND l.order_id = e.order_id AND l.event_id = e.id
                    JOIN sales_order o ON o.entity_id = e.entity_id AND o.id = e.order_id
                    WHERE e.entity_id = ? AND e.event_type = 'CUSTOMER_CANCELLATION'
                        AND e.recorded_at >= ? AND e.recorded_at < ? AND e.recorded_at <= ?
                        AND e.cohort_watermark <= ? AND e.customer_accepted_at <= ?
                        AND o.first_submitted_at IS NOT NULL
                        AND ((o.first_submission_watermark = 0 AND e.recorded_at > o.first_submitted_at)
                            OR (o.first_submission_watermark > 0
                                AND e.cohort_watermark > o.first_submission_watermark))
                    UNION ALL
                    SELECT o.id AS order_id, o.reference AS order_reference, o.account_id, o.account_reference,
                        o.account_name, o.currency, o.channel_origin, l.sku_id, l.sku_code, l.description,
                        l.unit_code, e.id AS event_id, 'ORDER_CANCELLATION' AS event_type,
                        e.occurred_at, l.line_number, -l.cancelled_quantity AS quantity_delta,
                        l.net_amount_delta
                    FROM sales_order_cancellation_event e
                    JOIN sales_order_cancellation_line l
                        ON l.entity_id = e.entity_id AND l.order_id = e.order_id AND l.event_id = e.id
                    JOIN sales_order o ON o.entity_id = e.entity_id AND o.id = e.order_id
                    WHERE e.entity_id = ? AND e.occurred_at >= ? AND e.occurred_at < ?
                        AND e.occurred_at <= ? AND e.cohort_watermark <= ?
                        AND o.first_submitted_at IS NOT NULL
                        AND ((o.first_submission_watermark = 0 AND e.occurred_at > o.first_submitted_at)
                            OR (o.first_submission_watermark > 0
                                AND e.cohort_watermark > o.first_submission_watermark))
                ) adjustment_events
                """;
        List<Object> eventArguments = List.of(entityId, fromInclusive, toExclusive, cutoff, snapshot.watermark(),
                entityId, fromInclusive, toExclusive, cutoff, snapshot.watermark(), cutoff,
                entityId, fromInclusive, toExclusive, cutoff, snapshot.watermark());
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + matchingEvents, Long.class, eventArguments.toArray());
        List<Object> pageArguments = new ArrayList<>(eventArguments);
        pageArguments.add(size + 1);
        pageArguments.add((long) page * size);
        List<SalesSubmittedOrderAdjustmentEvent> events = jdbc.query("SELECT order_id, order_reference, account_id, "
                        + "account_reference, account_name, currency, channel_origin, sku_id, sku_code, description, "
                        + "unit_code, event_id, event_type, occurred_at, line_number, quantity_delta, net_amount_delta "
                        + matchingEvents + " ORDER BY occurred_at, event_type, event_id, line_number, order_id "
                        + "LIMIT ? OFFSET ?",
                (rs, row) -> new SalesSubmittedOrderAdjustmentEvent(rs.getLong("order_id"),
                        rs.getString("order_reference"), rs.getLong("account_id"),
                        rs.getString("account_reference"), rs.getString("account_name"), rs.getString("currency"),
                        SalesOrderChannelOrigin.valueOf(rs.getString("channel_origin")), rs.getLong("sku_id"),
                        rs.getString("sku_code"), rs.getString("description"), rs.getString("unit_code"),
                        new SalesSubmittedOrderAdjustment(rs.getLong("event_id"),
                                SalesSubmittedOrderAdjustmentType.valueOf(rs.getString("event_type")),
                                rs.getTimestamp("occurred_at").toInstant(), rs.getInt("line_number"),
                                rs.getBigDecimal("quantity_delta"), rs.getBigDecimal("net_amount_delta"))),
                pageArguments.toArray());
        long matching = total == null ? 0 : total;
        return new SalesSubmittedOrderAdjustmentEventPage(events.subList(0, Math.min(size, events.size())),
                firstDate, lastDate, entityTimeZone, generatedAt, snapshot.watermark(), snapshot.token(), page, size,
                matching, page < MAX_PAGE && (long) (page + 1) * size < matching);
    }

    private List<SalesSubmittedOrderCohort> submittedOrderCohortEntries(long entityId,
                                                                         List<SubmittedOrderCohortHeader> headers,
                                                                         OffsetDateTime cutoff,
                                                                         SubmittedOrderCohortSnapshot snapshot) {
        if (headers.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = headers.stream().map(SubmittedOrderCohortHeader::id).toList();
        String orderIdParameters = placeholders(orderIds.size());
        List<Object> lineArguments = new ArrayList<>();
        lineArguments.add(entityId);
        lineArguments.addAll(orderIds);
        Map<Long, List<SalesSubmittedOrderCohortLine>> linesByOrder = new HashMap<>();
        orderIds.forEach(orderId -> linesByOrder.put(orderId, new ArrayList<>()));
        List<SubmittedOrderCohortLineRow> lineRows = jdbc.query("SELECT order_id, line_number, sku_id, sku_code, "
                        + "description, unit_code, quantity, net_amount FROM sales_order_submission_line "
                        + "WHERE entity_id = ? AND order_id IN (" + orderIdParameters + ") "
                        + "ORDER BY order_id, line_number",
                (rs, row) -> new SubmittedOrderCohortLineRow(rs.getLong("order_id"),
                        new SalesSubmittedOrderCohortLine(rs.getInt("line_number"), rs.getLong("sku_id"),
                                rs.getString("sku_code"), rs.getString("description"), rs.getString("unit_code"),
                                rs.getBigDecimal("quantity"), rs.getBigDecimal("net_amount"))), lineArguments.toArray());
        lineRows.forEach(row -> linesByOrder.get(row.orderId()).add(row.line()));

        String adjustmentsSql = ("""
                SELECT order_id, event_id, event_type, occurred_at, line_number, quantity_delta, net_amount_delta
                FROM (
                    SELECT a.order_id, a.id AS event_id, 'AMENDMENT' AS event_type,
                        a.cohort_event_at AS occurred_at, a.line_number,
                        a.new_quantity - a.prior_quantity AS quantity_delta,
                        a.new_net - a.prior_net AS net_amount_delta
                    FROM sales_order_amendment a
                    JOIN sales_order o ON o.entity_id = a.entity_id AND o.id = a.order_id
                    WHERE a.entity_id = ? AND a.order_id IN (%1$s)
                        AND a.cohort_watermark <= ? AND a.cohort_event_at <= ?
                        AND ((o.first_submission_watermark = 0 AND a.cohort_event_at > o.first_submitted_at)
                            OR (o.first_submission_watermark > 0
                                AND a.cohort_watermark > o.first_submission_watermark))
                    UNION ALL
                    SELECT e.order_id, e.id AS event_id, 'CUSTOMER_CANCELLATION' AS event_type,
                        e.recorded_at AS occurred_at, l.line_number, -l.cancelled_quantity AS quantity_delta,
                        l.net_amount_delta
                    FROM sales_order_commitment_event e
                    JOIN sales_order_customer_cancellation_line l
                        ON l.entity_id = e.entity_id AND l.order_id = e.order_id AND l.event_id = e.id
                    JOIN sales_order o ON o.entity_id = e.entity_id AND o.id = e.order_id
                    WHERE e.entity_id = ? AND e.order_id IN (%1$s) AND e.event_type = 'CUSTOMER_CANCELLATION'
                        AND e.cohort_watermark <= ? AND e.recorded_at <= ? AND e.customer_accepted_at <= ?
                        AND ((o.first_submission_watermark = 0 AND e.recorded_at > o.first_submitted_at)
                            OR (o.first_submission_watermark > 0
                                AND e.cohort_watermark > o.first_submission_watermark))
                    UNION ALL
                    SELECT e.order_id, e.id AS event_id, 'ORDER_CANCELLATION' AS event_type,
                        e.occurred_at, l.line_number, -l.cancelled_quantity AS quantity_delta,
                        l.net_amount_delta
                    FROM sales_order_cancellation_event e
                    JOIN sales_order_cancellation_line l
                        ON l.entity_id = e.entity_id AND l.order_id = e.order_id AND l.event_id = e.id
                    JOIN sales_order o ON o.entity_id = e.entity_id AND o.id = e.order_id
                    WHERE e.entity_id = ? AND e.order_id IN (%1$s)
                        AND e.cohort_watermark <= ? AND e.occurred_at <= ?
                        AND ((o.first_submission_watermark = 0 AND e.occurred_at > o.first_submitted_at)
                            OR (o.first_submission_watermark > 0
                                AND e.cohort_watermark > o.first_submission_watermark))
                ) submitted_adjustments
                ORDER BY occurred_at, event_id, line_number, event_type
                """).formatted(orderIdParameters);
        List<Object> adjustmentArguments = new ArrayList<>();
        adjustmentArguments.add(entityId);
        adjustmentArguments.addAll(orderIds);
        adjustmentArguments.add(snapshot.watermark());
        adjustmentArguments.add(cutoff);
        adjustmentArguments.add(entityId);
        adjustmentArguments.addAll(orderIds);
        adjustmentArguments.add(snapshot.watermark());
        adjustmentArguments.add(cutoff);
        adjustmentArguments.add(cutoff);
        adjustmentArguments.add(entityId);
        adjustmentArguments.addAll(orderIds);
        adjustmentArguments.add(snapshot.watermark());
        adjustmentArguments.add(cutoff);
        List<SubmittedOrderCohortAdjustmentRow> adjustmentRows = jdbc.query(adjustmentsSql,
                (rs, row) -> new SubmittedOrderCohortAdjustmentRow(rs.getLong("order_id"),
                        new SalesSubmittedOrderAdjustment(rs.getLong("event_id"),
                                SalesSubmittedOrderAdjustmentType.valueOf(rs.getString("event_type")),
                                rs.getTimestamp("occurred_at").toInstant(), rs.getInt("line_number"),
                                rs.getBigDecimal("quantity_delta"), rs.getBigDecimal("net_amount_delta"))),
                adjustmentArguments.toArray());
        Map<Long, List<SalesSubmittedOrderAdjustment>> adjustmentsByOrder = new HashMap<>();
        orderIds.forEach(orderId -> adjustmentsByOrder.put(orderId, new ArrayList<>()));
        adjustmentRows.forEach(row -> adjustmentsByOrder.get(row.orderId()).add(row.adjustment()));

        return headers.stream().map(header -> new SalesSubmittedOrderCohort(header.id(), header.reference(),
                header.accountId(), header.accountReference(), header.accountName(), header.currency(),
                header.orderDate(), header.firstSubmittedAt(), header.status(), header.channelOrigin(),
                linesByOrder.get(header.id()), adjustmentsByOrder.get(header.id()))).toList();
    }

    private SalesOrderPromiseEvidence promiseEvidenceRow(java.sql.ResultSet rs, int row) throws SQLException {
        java.sql.Timestamp customerAcceptedAt = rs.getTimestamp("customer_accepted_at");
        java.sql.Timestamp recordedAt = rs.getTimestamp("recorded_at");
        java.sql.Date promisedDate = rs.getDate("promised_date");
        return new SalesOrderPromiseEvidence(rs.getLong("order_id"), rs.getString("order_reference"),
                rs.getTimestamp("order_created_at").toInstant(),
                SalesOrderPromiseEvidenceType.valueOf(rs.getString("event_type")),
                nullableLong(rs, "event_id"), nullableInteger(rs, "revision_number"),
                nullableLong(rs, "previous_revision_id"), nullableInteger(rs, "line_number"),
                nullableLong(rs, "sku_id"), rs.getString("sku_code"), rs.getString("description"),
                customerAcceptedAt == null ? null : customerAcceptedAt.toInstant(),
                recordedAt == null ? null : recordedAt.toInstant(),
                promisedDate == null ? null : promisedDate.toLocalDate(), rs.getString("entity_time_zone"),
                (Boolean) rs.getObject("effective"), rs.getBigDecimal("quantity"), rs.getString("unit_code"),
                rs.getBigDecimal("base_quantity"), rs.getString("base_unit_code"));
    }

    @Override
    public SalesPage<SalesOrder> holdQueue(Actor actor, long entityId, String text, int page, int size) {
        return searchOrders(actor, entityId, text, SalesOrderStatus.ON_HOLD, page, size);
    }

    @Override
    public SalesPage<SalesBacklogLine> backlog(Actor actor, long entityId, String text, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String term = text == null ? "" : text.trim();
        String filter = " FROM sales_order_line l JOIN sales_order o ON o.entity_id = l.entity_id "
                + "AND o.id = l.order_id WHERE l.entity_id = ? AND o.status NOT IN "
                + "('DRAFT', 'ON_HOLD', 'CANCELLED', 'FULFILLED', 'PARTIALLY_CANCELLED') "
                + "AND l.ordered_quantity > l.reserved_quantity + l.shipped_quantity + l.cancelled_quantity "
                + "AND (LOCATE(LOWER(?), LOWER(o.reference)) > 0 OR LOCATE(LOWER(?), LOWER(o.account_name)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + filter, Long.class,
                entityId, term, term, term);
        List<SalesBacklogLine> entries = jdbc.query("SELECT o.id AS order_id, o.reference AS order_reference, "
                        + "o.account_name AS account_name, l.*" + filter
                        + " ORDER BY o.order_date, o.id, l.line_number LIMIT ? OFFSET ?",
                (rs, row) -> new SalesBacklogLine(rs.getLong("order_id"), rs.getString("order_reference"),
                        rs.getString("account_name"), lineRow(rs)),
                entityId, term, term, term, size + 1, (long) page * size);
        return new SalesPage<>(entries.subList(0, Math.min(size, entries.size())),
                total == null ? 0 : total, entries.size() > size && page < MAX_PAGE);
    }

    @Override
    @Transactional
    public void submitOrder(Actor actor, long entityId, long orderId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        OrderHeader order = header(entityId, orderId);
        if (order.status() != SalesOrderStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft sales order can be submitted.");
        }
        CrmAccount account = customer(actor, entityId, order.accountId());
        SalesOrderStatus next = account.creditStatus() == CreditStatus.APPROVED
                ? SalesOrderStatus.OPEN : SalesOrderStatus.ON_HOLD;
        String reason = next == SalesOrderStatus.ON_HOLD
                ? "CRM credit status is " + account.creditStatus() + "." : null;
        SalesOrder submittedOrder = order(actor, entityId, orderId);
        Instant submittedAt = clock.instant();
        long submissionWatermark = nextSubmittedOrderCohortWatermark();
        int updated = jdbc.update("UPDATE sales_order SET status = ?, credit_status = ?, hold_reason = ?, "
                        + "first_submitted_at = ?, first_submission_watermark = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND first_submitted_at IS NULL",
                next.name(), account.creditStatus().name(), reason, submittedAt.atOffset(ZoneOffset.UTC),
                submissionWatermark, entityId, orderId);
        if (updated != 1) {
            throw new IllegalStateException("Sales order first-submission snapshot could not be recorded.");
        }
        int snapshots = 0;
        for (SalesOrderLine line : submittedOrder.lines()) {
            snapshots += jdbc.update("INSERT INTO sales_order_submission_line (entity_id, order_id, line_number, "
                            + "sku_id, sku_code, description, unit_code, quantity, net_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, orderId, line.lineNumber(), line.skuId(), line.skuCode(), line.description(),
                    line.unitCode(), line.orderedQuantity(), line.netAmount());
        }
        if (snapshots != submittedOrder.lines().size()) {
            throw new IllegalStateException("Sales order first-submission lines were not completely recorded.");
        }
        appendOrderHistory(actor, entityId, orderId, SalesOrderStatus.DRAFT, next,
                reason == null ? "Order submitted; CRM credit approved." : reason, submittedAt);
        audit(actor, "Sales order submitted: " + order.reference() + " (" + next + ")");
    }

    @Override
    @Transactional
    public void releaseCreditHold(Actor actor, long entityId, long orderId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        OrderHeader order = header(entityId, orderId);
        if (order.status() != SalesOrderStatus.ON_HOLD) {
            throw new IllegalArgumentException("Only a credit-held order can be released.");
        }
        String note = required(reason, 240, "credit release reason");
        CrmAccount account = customer(actor, entityId, order.accountId());
        if (account.creditStatus() != CreditStatus.APPROVED) {
            throw new IllegalArgumentException("CRM credit must be APPROVED before releasing this order.");
        }
        jdbc.update("UPDATE sales_order SET status = 'OPEN', credit_status = 'APPROVED', hold_reason = NULL, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ?", entityId, orderId);
        appendOrderHistory(actor, entityId, orderId, SalesOrderStatus.ON_HOLD, SalesOrderStatus.OPEN, note);
        audit(actor, "Sales credit hold released: " + order.reference());
    }

    @Override
    @Transactional
    public void amendLine(Actor actor, long entityId, long orderId, int lineNumber,
                         BigDecimal newOrderedQuantity, BigDecimal newUnitPrice, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        OrderHeader order = header(entityId, orderId);
        if (Set.of(SalesOrderStatus.FULFILLED, SalesOrderStatus.CANCELLED,
                SalesOrderStatus.PARTIALLY_CANCELLED).contains(order.status())) {
            throw new IllegalArgumentException("A completed or cancelled order cannot be amended.");
        }
        SalesOrderLine line = requireLine(entityId, orderId, lineNumber);
        BigDecimal quantity = positiveQuantity(newOrderedQuantity, "amended order quantity");
        BigDecimal price = newUnitPrice == null ? line.unitPrice()
                : nonNegative(newUnitPrice, "amended unit price");
        String note = required(reason, 240, "amendment reason");
        if (quantity.compareTo(line.reservedQuantity().add(line.shippedQuantity())
                .add(line.cancelledQuantity())) < 0) {
            throw new IllegalArgumentException("Amended quantity cannot be below reserved, shipped or cancelled units.");
        }
        if (order.quotationId() != null
                && (quantity.compareTo(line.originalQuantity()) > 0 || price.compareTo(line.unitPrice()) != 0)) {
            throw new IllegalArgumentException("Quote-based orders cannot exceed accepted quantity or change quoted price.");
        }
        if (line.shippedQuantity().signum() > 0 || line.invoicedQuantity().signum() > 0) {
            if (price.compareTo(line.unitPrice()) != 0) {
                throw new IllegalArgumentException("A shipped or invoiced line's price snapshot is immutable.");
            }
        }
        if (quantity.compareTo(line.orderedQuantity()) == 0 && price.compareTo(line.unitPrice()) == 0) {
            return;
        }
        String source = line.priceSource();
        String negotiationReason = line.negotiationReason();
        LineAmounts amounts;
        if (price.compareTo(line.unitPrice()) != 0 || line.priceSource().equals("NEGOTIATED")) {
            source = "NEGOTIATED";
            if (price.compareTo(line.unitPrice()) != 0) {
                negotiationReason = note;
            }
            amounts = negotiatedAmounts(quantity, price, line.taxRate(), line.taxInclusive());
        } else {
            BigDecimal factor = quantity.divide(line.orderedQuantity(), MathContext.DECIMAL128);
            BigDecimal subtotal = money(line.subtotal().multiply(factor));
            BigDecimal discount = money(line.discount().multiply(factor));
            BigDecimal net = money(line.netAmount().multiply(factor));
            BigDecimal tax = money(line.taxAmount().multiply(factor));
            amounts = new LineAmounts(subtotal, discount, net, tax, net.add(tax).setScale(2));
        }
        Instant changedAt = clock.instant();
        long cohortWatermark = nextSubmittedOrderCohortWatermark();
        jdbc.update("INSERT INTO sales_order_amendment (entity_id, order_id, line_number, prior_quantity, "
                        + "new_quantity, prior_unit_price, new_unit_price, prior_net, new_net, prior_tax, new_tax, "
                        + "reason, changed_by, cohort_event_at, cohort_watermark) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, orderId, lineNumber, line.orderedQuantity(), quantity, line.unitPrice(), price,
                line.netAmount(), amounts.net(), line.taxAmount(), amounts.tax(), note, actor.id(),
                changedAt.atOffset(ZoneOffset.UTC), cohortWatermark);
        jdbc.update("UPDATE sales_order_line SET ordered_quantity = ?, unit_price = ?, subtotal = ?, discount = ?, "
                        + "net_amount = ?, tax_amount = ?, gross_amount = ?, price_source = ?, "
                        + "negotiation_reason = ? WHERE entity_id = ? AND order_id = ? AND line_number = ?",
                quantity, price, amounts.subtotal(), amounts.discount(), amounts.net(), amounts.tax(),
                amounts.gross(), source, negotiationReason, entityId, orderId, lineNumber);
        recalculateCommission(entityId, orderId);
        SalesOrderStatus next = refreshStatus(actor, entityId, orderId);
        appendOrderHistory(actor, entityId, orderId, order.status(), next,
                "Line " + lineNumber + " amended: " + note);
        audit(actor, "Sales order line amended: " + order.reference() + " line " + lineNumber);
    }

    @Override
    @Transactional
    public long recordCustomerCommitment(Actor actor, long entityId, long orderId, String requestKey,
                                         LocalDate promisedDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        String key = code(requestKey, 60, "customer commitment retry key");
        LocalDate date = requiredDate(promisedDate, "customer promised date");
        String hash = payloadHash("PROMISE|" + entityId + "|" + orderId + "|" + date);
        Long existingId = existingCommitmentEvent(entityId, key, hash);
        if (existingId != null) {
            return existingId;
        }

        SalesOrder order = order(actor, entityId, orderId);
        if (crm.account(actor, entityId, order.accountId()).creditStatus() != CreditStatus.APPROVED) {
            throw new IllegalArgumentException("A customer commitment requires approved CRM credit.");
        }
        Integer promises = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_commitment_event "
                        + "WHERE entity_id = ? AND order_id = ? AND event_type = 'PROMISE'",
                Integer.class, entityId, orderId);
        if (promises != null && promises != 0) {
            throw new IllegalArgumentException("A customer commitment already exists for this order.");
        }
        String timeZone = platform.entityTimeZone(actor, entityId);
        ZoneId.of(timeZone);
        Instant acceptedAt = clock.instant();
        Instant recordedAt = clock.instant();
        long evidenceWatermark = nextPromiseEvidenceWatermark();
        long eventId = insertId("INSERT INTO sales_order_commitment_event (entity_id, order_id, "
                        + "promise_evidence_watermark, event_type, revision_number, request_key, request_hash, "
                        + "customer_accepted_at, recorded_at, promised_date, entity_time_zone, effective, recorded_by) "
                        + "VALUES (?, ?, ?, 'PROMISE', 1, ?, ?, ?, ?, ?, ?, TRUE, ?)",
                entityId, orderId, evidenceWatermark, key, hash, acceptedAt.atOffset(ZoneOffset.UTC),
                recordedAt.atOffset(ZoneOffset.UTC), date, timeZone, actor.id());
        for (SalesOrderLine line : order.lines()) {
            insertCommitmentLine(actor, entityId, orderId, eventId, line, line.orderedQuantity());
        }
        audit(actor, "Sales customer commitment recorded for order " + order.reference());
        return eventId;
    }

    @Override
    @Transactional
    public long amendCustomerCommitment(Actor actor, long entityId, long orderId, String requestKey,
                                        LocalDate promisedDate, List<SalesOrderPromiseLineRequest> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        String key = code(requestKey, 60, "customer commitment amendment retry key");
        LocalDate date = requiredDate(promisedDate, "amended customer promised date");
        List<SalesOrderPromiseLineRequest> requestedLines = normalizePromiseLines(lines);
        String hash = promiseAmendmentHash(orderId, date, requestedLines);
        Long existingId = existingCommitmentEvent(entityId, key, hash);
        if (existingId != null) {
            return existingId;
        }

        SalesOrder order = order(actor, entityId, orderId);
        CommitmentRevision prior = currentCommitmentRevision(entityId, orderId);
        Map<Integer, SalesOrderLine> orderLines = orderLinesByNumber(order);
        validateCompletePromiseLines(requestedLines, orderLines);
        int revisionNumber = nextCommitmentRevision(entityId, orderId);
        String timeZone = platform.entityTimeZone(actor, entityId);
        ZoneId.of(timeZone);
        Instant acceptedAt = clock.instant();
        Instant recordedAt = clock.instant();
        Instant priorDue = promiseDateStart(prior.promisedDate(), prior.zone());
        boolean effective = acceptedAt.isBefore(priorDue) && recordedAt.isBefore(priorDue);
        long evidenceWatermark = nextPromiseEvidenceWatermark();
        long eventId = insertId("INSERT INTO sales_order_commitment_event (entity_id, order_id, "
                        + "promise_evidence_watermark, event_type, revision_number, previous_revision_id, "
                        + "request_key, request_hash, customer_accepted_at, recorded_at, promised_date, "
                        + "entity_time_zone, effective, recorded_by) "
                        + "VALUES (?, ?, ?, 'AMENDMENT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, orderId, evidenceWatermark, revisionNumber, prior.id(), key, hash,
                acceptedAt.atOffset(ZoneOffset.UTC),
                recordedAt.atOffset(ZoneOffset.UTC), date, timeZone, effective, actor.id());
        for (SalesOrderPromiseLineRequest requested : requestedLines) {
            SalesOrderLine line = orderLines.get(requested.lineNumber());
            insertCommitmentLine(actor, entityId, orderId, eventId, line, requested.promisedQuantity());
        }
        audit(actor, "Sales customer commitment amended for order " + order.reference());
        return eventId;
    }

    @Override
    @Transactional
    public long recordCustomerCancellation(Actor actor, long entityId, long orderId, String requestKey,
                                           List<SalesOrderCustomerCancellationLineRequest> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        String key = code(requestKey, 60, "customer cancellation retry key");
        List<SalesOrderCustomerCancellationLineRequest> requestedLines = normalizeCustomerCancellationLines(lines);
        String hash = customerCancellationHash(orderId, requestedLines);
        Long existingId = existingCommitmentEvent(entityId, key, hash);
        if (existingId != null) {
            return existingId;
        }

        SalesOrder order = order(actor, entityId, orderId);
        CommitmentRevision prior = currentCommitmentRevision(entityId, orderId);
        Map<Integer, SalesOrderLine> orderLines = orderLinesByNumber(order);
        Map<Integer, BigDecimal> promisedQuantities = commitmentQuantities(entityId, orderId, prior.id());
        Map<Integer, BigDecimal> cancelledQuantities = effectiveCustomerCancellationQuantities(
                entityId, orderId, prior.id());
        for (SalesOrderCustomerCancellationLineRequest requested : requestedLines) {
            BigDecimal promised = promisedQuantities.get(requested.lineNumber());
            if (promised == null || !orderLines.containsKey(requested.lineNumber())) {
                throw new IllegalArgumentException("Customer cancellation line is not part of the current commitment.");
            }
            BigDecimal previouslyCancelled = cancelledQuantities.getOrDefault(requested.lineNumber(), BigDecimal.ZERO);
            if (requested.cancelledQuantity().compareTo(promised.subtract(previouslyCancelled)) > 0) {
                throw new IllegalArgumentException("Customer cancellation exceeds the remaining committed quantity.");
            }
        }

        Instant acceptedAt = clock.instant();
        Instant recordedAt = clock.instant();
        Instant priorDue = promiseDateStart(prior.promisedDate(), prior.zone());
        boolean effective = acceptedAt.isBefore(priorDue) && recordedAt.isBefore(priorDue);
        long evidenceWatermark = nextPromiseEvidenceWatermark();
        long cohortWatermark = nextSubmittedOrderCohortWatermark();
        long eventId = insertId("INSERT INTO sales_order_commitment_event (entity_id, order_id, "
                        + "promise_evidence_watermark, cohort_watermark, event_type, previous_revision_id, "
                        + "request_key, request_hash, "
                        + "customer_accepted_at, recorded_at, promised_date, entity_time_zone, effective, recorded_by) "
                        + "VALUES (?, ?, ?, ?, 'CUSTOMER_CANCELLATION', ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, orderId, evidenceWatermark, cohortWatermark, prior.id(), key, hash,
                acceptedAt.atOffset(ZoneOffset.UTC),
                recordedAt.atOffset(ZoneOffset.UTC), prior.promisedDate(), prior.zone().getId(), effective, actor.id());
        for (SalesOrderCustomerCancellationLineRequest requested : requestedLines) {
            insertCustomerCancellationLine(actor, entityId, orderId, eventId,
                    orderLines.get(requested.lineNumber()), requested.cancelledQuantity());
        }
        audit(actor, "Sales customer cancellation recorded for order " + order.reference());
        return eventId;
    }

    @Override
    @Transactional
    public long reserveLine(Actor actor, long entityId, long orderId, int lineNumber, String requestKey,
                            BigDecimal requestedQuantity, LocalDate reservedOn, String lotCode, String serialCode) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        String key = code(requestKey, 60, "reservation retry key");
        BigDecimal quantity = positiveQuantity(requestedQuantity, "reservation quantity");
        LocalDate date = requiredDate(reservedOn, "reservation date");
        String normalizedLot = optionalText(lotCode).toUpperCase(Locale.ROOT);
        String normalizedSerial = optionalText(serialCode);
        String requestHash = payloadHash(orderId + "|" + lineNumber + "|" + decimal(quantity) + "|" + date
                + "|" + normalizedLot + "|" + normalizedSerial);
        Long existingId = jdbc.query("SELECT id FROM sales_order_reservation WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        SalesOrder order = order(actor, entityId, orderId);
        if (existingId != null) {
            SalesReservation existing = reservationRow(entityId, existingId);
            String existingHash = jdbc.queryForObject("SELECT request_hash FROM sales_order_reservation "
                    + "WHERE entity_id = ? AND id = ?", String.class, entityId, existingId);
            if (requestHash.equals(existingHash)) {
                return existing.id();
            }
            throw new IllegalArgumentException("Reservation retry key already belongs to another request.");
        }
        if (order.status() == SalesOrderStatus.DRAFT || order.status() == SalesOrderStatus.ON_HOLD
                || order.status() == SalesOrderStatus.CANCELLED || order.status() == SalesOrderStatus.FULFILLED
                || order.status() == SalesOrderStatus.PARTIALLY_CANCELLED) {
            throw new IllegalArgumentException("This order is not eligible for stock reservation.");
        }
        SalesOrderLine line = requireLine(entityId, orderId, lineNumber);
        BigDecimal outstanding = line.orderedQuantity().subtract(line.reservedQuantity())
                .subtract(line.shippedQuantity()).subtract(line.cancelledQuantity());
        if (quantity.compareTo(outstanding) > 0) {
            throw new IllegalArgumentException("Reservation quantity exceeds the order line's backorder quantity.");
        }
        String inventoryReference = "SO-" + payloadHash(entityId + "|" + orderId + "|" + lineNumber + "|" + key)
                .substring(0, 13);
        long inventoryId = inventory.reserve(actor, entityId, inventoryReference, line.skuId(), quantity,
                line.unitCode(), date, normalizedLot.isEmpty() ? null : normalizedLot,
                normalizedSerial.isEmpty() ? null : normalizedSerial);
        long id = insertId("INSERT INTO sales_order_reservation (entity_id, order_id, line_number, request_key, "
                        + "request_hash, inventory_reservation_id, quantity, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE')",
                entityId, orderId, lineNumber, key, requestHash, inventoryId, quantity);
        jdbc.update("UPDATE sales_order_line SET reserved_quantity = reserved_quantity + ? "
                        + "WHERE entity_id = ? AND order_id = ? AND line_number = ?",
                quantity, entityId, orderId, lineNumber);
        SalesOrderStatus next = refreshStatus(actor, entityId, orderId);
        appendOrderHistory(actor, entityId, orderId, order.status(), next,
                "Reserved " + quantity.toPlainString() + " " + line.unitCode() + " on line " + lineNumber + ".");
        audit(actor, "Sales order stock reserved: " + order.reference() + " line " + lineNumber);
        return id;
    }

    @Override
    @Transactional
    public void releaseReservation(Actor actor, long entityId, long reservationId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        SalesReservation reservation = reservationRow(entityId, reservationId);
        lockOrder(entityId, reservation.orderId());
        OrderHeader order = header(entityId, reservation.orderId());
        releaseReservationLocked(actor, entityId, reservation, required(reason, 240, "release reason"));
        SalesOrderLine line = requireLine(entityId, reservation.orderId(), reservation.lineNumber());
        jdbc.update("UPDATE sales_order_line SET reserved_quantity = reserved_quantity - ? "
                        + "WHERE entity_id = ? AND order_id = ? AND line_number = ? AND reserved_quantity >= ?",
                reservation.quantity(), entityId, reservation.orderId(), reservation.lineNumber(),
                reservation.quantity());
        SalesOrderStatus next = refreshStatus(actor, entityId, reservation.orderId());
        appendOrderHistory(actor, entityId, reservation.orderId(), order.status(), next,
                "Released reservation for line " + reservation.lineNumber() + ": " + reason);
        audit(actor, "Sales order reservation released: " + order.reference() + " line " + line.lineNumber());
    }

    @Override
    @Transactional
    public long fulfillReservation(Actor actor, long entityId, long reservationId, String fulfillmentKey) {
        return fulfillReservation(actor, entityId, reservationId, fulfillmentKey, null, false);
    }

    @Override
    @Transactional
    public long fulfillReservation(Actor actor, long entityId, long reservationId, String fulfillmentKey,
                                   LocalDate shippedOn) {
        return fulfillReservation(actor, entityId, reservationId, fulfillmentKey, shippedOn, true);
    }

    private long fulfillReservation(Actor actor, long entityId, long reservationId, String fulfillmentKey,
                                    LocalDate shippedOn, boolean dateAware) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String key = code(fulfillmentKey, 60, "fulfillment retry key");
        LocalDate shipmentDate = dateAware ? requiredDate(shippedOn, "shipment date") : null;
        Long prior = jdbc.query("SELECT id FROM sales_order_reservation WHERE entity_id = ? AND fulfillment_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (prior != null) {
            SalesReservation completed = reservationRow(entityId, prior);
            if (completed.id() == reservationId) {
                if (!dateAware) {
                    return completed.inventoryMovementId();
                }
                long movementId = inventory.fulfillReservation(actor, entityId,
                        completed.inventoryReservationId(), shipmentDate);
                if (completed.inventoryMovementId() == null || completed.inventoryMovementId() != movementId) {
                    throw new IllegalStateException("Sales fulfillment does not match its Inventory movement.");
                }
                return movementId;
            }
            throw new IllegalArgumentException("Fulfillment retry key already belongs to another reservation.");
        }
        SalesReservation reservation = reservationRow(entityId, reservationId);
        lockOrder(entityId, reservation.orderId());
        OrderHeader order = header(entityId, reservation.orderId());
        if (reservation.status().equals("FULFILLED")) {
            if (key.equals(reservation.fulfillmentKey())) {
                return reservation.inventoryMovementId();
            }
            throw new IllegalArgumentException("Reservation was already fulfilled with another retry key.");
        }
        if (!reservation.status().equals("ACTIVE")) {
            throw new IllegalArgumentException("Only an active order reservation can be fulfilled.");
        }
        if (order.status() == SalesOrderStatus.ON_HOLD || order.status() == SalesOrderStatus.DRAFT
                || order.status() == SalesOrderStatus.CANCELLED) {
            throw new IllegalArgumentException("Credit-held or inactive orders cannot be fulfilled.");
        }
        SalesOrderLine line = requireLine(entityId, reservation.orderId(), reservation.lineNumber());
        long movementId = dateAware
                ? inventory.fulfillReservation(actor, entityId, reservation.inventoryReservationId(), shipmentDate)
                : inventory.fulfillReservation(actor, entityId, reservation.inventoryReservationId());
        jdbc.update("UPDATE sales_order_reservation SET status = 'FULFILLED', fulfillment_key = ?, "
                        + "inventory_movement_id = ? WHERE entity_id = ? AND id = ? AND status = 'ACTIVE'",
                key, movementId, entityId, reservationId);
        jdbc.update("UPDATE sales_order_line SET reserved_quantity = reserved_quantity - ?, "
                        + "shipped_quantity = shipped_quantity + ? WHERE entity_id = ? AND order_id = ? "
                        + "AND line_number = ? AND reserved_quantity >= ? "
                        + "AND shipped_quantity + ? + cancelled_quantity <= ordered_quantity",
                reservation.quantity(), reservation.quantity(), entityId, reservation.orderId(),
                reservation.lineNumber(), reservation.quantity(), reservation.quantity());
        SalesOrderStatus next = refreshStatus(actor, entityId, reservation.orderId());
        appendOrderHistory(actor, entityId, reservation.orderId(), order.status(), next,
                "Fulfilled " + reservation.quantity().toPlainString() + " " + line.unitCode()
                        + " from Inventory movement " + movementId + ".");
        audit(actor, "Sales order quantity fulfilled: " + order.reference() + " line " + line.lineNumber());
        return movementId;
    }

    @Override
    @Transactional
    public void cancelRemaining(Actor actor, long entityId, long orderId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        OrderHeader order = header(entityId, orderId);
        if (Set.of(SalesOrderStatus.FULFILLED, SalesOrderStatus.CANCELLED,
                SalesOrderStatus.PARTIALLY_CANCELLED).contains(order.status())) {
            throw new IllegalArgumentException("Completed or cancelled order quantity cannot be cancelled again.");
        }
        String note = required(reason, 240, "cancellation reason");
        List<SalesReservation> active = reservations(actor, entityId, orderId).stream()
                .filter(reservation -> reservation.status().equals("ACTIVE")).toList();
        for (SalesReservation reservation : active) {
            releaseReservationLocked(actor, entityId, reservation, note);
        }
        List<SalesOrderLine> lines = order(actor, entityId, orderId).lines();
        List<OrderCancellationLine> cancelledLines = new ArrayList<>();
        for (SalesOrderLine line : lines) {
            BigDecimal remaining = line.orderedQuantity().subtract(line.shippedQuantity())
                    .subtract(line.cancelledQuantity());
            if (remaining.signum() > 0) {
                cancelledLines.add(new OrderCancellationLine(line, remaining,
                        cancellationNetAmountDelta(line, remaining)));
            }
        }
        if (cancelledLines.isEmpty()) {
            throw new IllegalArgumentException("The order has no remaining quantity to cancel.");
        }
        Instant occurredAt = clock.instant();
        long cohortWatermark = nextSubmittedOrderCohortWatermark();
        long eventId = insertId("INSERT INTO sales_order_cancellation_event (entity_id, order_id, "
                        + "cohort_watermark, occurred_at, reason, recorded_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, orderId, cohortWatermark, occurredAt.atOffset(ZoneOffset.UTC), note, actor.id());
        for (OrderCancellationLine cancelled : cancelledLines) {
            SalesOrderLine line = cancelled.line();
            BigDecimal remaining = cancelled.quantity();
            jdbc.update("UPDATE sales_order_line SET reserved_quantity = 0, cancelled_quantity = "
                            + "cancelled_quantity + ? WHERE entity_id = ? AND order_id = ? AND line_number = ?",
                    remaining, entityId, orderId, line.lineNumber());
            insertOrderCancellationLine(entityId, orderId, eventId, line, remaining,
                    cancelled.netAmountDelta());
        }
        recalculateCommission(entityId, orderId);
        SalesOrderStatus next = refreshStatus(actor, entityId, orderId);
        appendOrderHistory(actor, entityId, orderId, order.status(), next, note);
        audit(actor, "Sales order remaining quantity cancelled: " + order.reference());
    }

    @Override
    @Transactional
    public long requestReturn(Actor actor, long entityId, long orderId, String reference, String sourceKey,
                              String reason, List<SalesReturnLineRequest> requestedLines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        String ref = code(reference, 40, "return reference");
        String key = code(sourceKey, 60, "return retry key");
        String note = required(reason, 240, "return reason");
        List<SalesReturnLineRequest> lines = returnLines(requestedLines);
        String hash = payloadHash(orderId + "|" + ref + "|" + note + "|" + lines.stream()
                .map(line -> line.lineNumber() + ":" + decimal(line.quantity())).toList());
        Long existing = jdbc.query("SELECT id FROM sales_return_authorization WHERE entity_id = ? AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            String existingHash = jdbc.queryForObject("SELECT payload_hash FROM sales_return_authorization "
                    + "WHERE entity_id = ? AND id = ?", String.class, entityId, existing);
            if (hash.equals(existingHash)) {
                return existing;
            }
            throw new IllegalArgumentException("Return retry key already belongs to another request.");
        }
        SalesOrder order = order(actor, entityId, orderId);
        if (order.status() == SalesOrderStatus.DRAFT) {
            throw new IllegalArgumentException("Returns require an order that has shipped quantity.");
        }
        List<ReturnAmount> amounts = new ArrayList<>();
        for (SalesReturnLineRequest requested : lines) {
            SalesOrderLine line = requireLine(entityId, orderId, requested.lineNumber());
            BigDecimal prior = authorizedReturns(entityId, orderId, requested.lineNumber());
            BigDecimal available = line.shippedQuantity().subtract(prior);
            if (requested.quantity().compareTo(available) > 0) {
                throw new IllegalArgumentException("Return quantity exceeds delivered quantity less prior authorizations.");
            }
            amounts.add(new ReturnAmount(line, requested.quantity(), prior));
        }
        long returnId = insertId("INSERT INTO sales_return_authorization (entity_id, order_id, reference, "
                        + "source_key, payload_hash, status, reason, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, 'REQUESTED', ?, ?)",
                entityId, orderId, ref, key, hash, note, actor.id());
        for (ReturnAmount amount : amounts) {
            jdbc.update("INSERT INTO sales_return_line (entity_id, return_id, order_id, line_number, "
                            + "authorized_quantity, previously_authorized_quantity) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, returnId, orderId, amount.line().lineNumber(), amount.quantity(), amount.prior());
        }
        appendReturnHistory(actor, entityId, returnId, null, SalesReturnStatus.REQUESTED, note);
        appendOrderHistory(actor, entityId, orderId, order.status(), order.status(),
                "Return " + ref + " requested for shipped lines.");
        audit(actor, "Sales return authorization requested: " + ref);
        return returnId;
    }

    @Override
    @Transactional
    public void decideReturn(Actor actor, long entityId, long returnId, boolean approve, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ReturnHeader header = returnHeader(entityId, returnId);
        lockOrder(entityId, header.orderId());
        String note = required(reason, 240, "return decision reason");
        SalesReturnStatus target = approve ? SalesReturnStatus.APPROVED : SalesReturnStatus.REJECTED;
        if (header.status() == target && note.equals(header.decisionReason())) {
            return;
        }
        if (header.status() != SalesReturnStatus.REQUESTED) {
            throw new IllegalArgumentException("Only a requested return can be decided.");
        }
        if (approve) {
            for (SalesReturnLine line : returnAuthorization(actor, entityId, returnId).lines()) {
                SalesOrderLine orderLine = requireLine(entityId, header.orderId(), line.lineNumber());
                BigDecimal prior = authorizedReturnsExcluding(entityId, header.orderId(),
                        line.lineNumber(), returnId);
                if (line.authorizedQuantity().compareTo(orderLine.shippedQuantity().subtract(prior)) > 0) {
                    throw new IllegalArgumentException("Return approval exceeds shipped quantity less prior returns.");
                }
            }
        }
        jdbc.update("UPDATE sales_return_authorization SET status = ?, decision_reason = ? "
                        + "WHERE entity_id = ? AND id = ?",
                target.name(), note, entityId, returnId);
        appendReturnHistory(actor, entityId, returnId, SalesReturnStatus.REQUESTED, target, note);
        audit(actor, "Sales return authorization " + target.name().toLowerCase(Locale.ROOT) + ": "
                + header.reference());
    }

    @Override
    public SalesReturnAuthorization returnAuthorization(Actor actor, long entityId, long returnId) {
        authorizeRead(actor, entityId);
        ReturnHeader header = returnHeader(entityId, returnId);
        List<SalesReturnLine> lines = jdbc.query("SELECT rl.line_number, l.sku_code, l.description, "
                        + "rl.authorized_quantity, l.shipped_quantity, rl.previously_authorized_quantity "
                        + "FROM sales_return_line rl JOIN sales_order_line l ON l.entity_id = rl.entity_id "
                        + "AND l.order_id = rl.order_id AND l.line_number = rl.line_number "
                        + "WHERE rl.entity_id = ? AND rl.return_id = ? ORDER BY rl.line_number",
                (rs, row) -> new SalesReturnLine(rs.getInt("line_number"), rs.getString("sku_code"),
                        rs.getString("description"), rs.getBigDecimal("authorized_quantity"),
                        rs.getBigDecimal("shipped_quantity"), rs.getBigDecimal("previously_authorized_quantity")),
                entityId, returnId);
        return new SalesReturnAuthorization(header.id(), header.orderId(), header.reference(), header.sourceKey(),
                header.status(), header.reason(), header.createdAt(), lines);
    }

    @Override
    public SalesPage<SalesReturnAuthorization> searchReturns(Actor actor, long entityId, String text,
                                                              SalesReturnStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String term = text == null ? "" : text.trim();
        String base = " FROM sales_return_authorization r JOIN sales_order o ON o.entity_id = r.entity_id "
                + "AND o.id = r.order_id WHERE r.entity_id = ? "
                + "AND (? IS NULL OR r.status = ?) AND (LOCATE(LOWER(?), LOWER(r.reference)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(o.reference)) > 0)";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + base, Long.class, entityId,
                status == null ? null : status.name(), status == null ? null : status.name(), term, term);
        List<Long> ids = jdbc.queryForList("SELECT r.id" + base
                        + " ORDER BY r.created_at DESC, r.id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, status == null ? null : status.name(),
                status == null ? null : status.name(), term, term, size + 1, (long) page * size);
        boolean hasNext = ids.size() > size && page < MAX_PAGE;
        List<SalesReturnAuthorization> entries = ids.subList(0, Math.min(size, ids.size())).stream()
                .map(id -> returnAuthorization(actor, entityId, id)).toList();
        return new SalesPage<>(entries, total == null ? 0 : total, hasNext);
    }

    @Override
    public List<SalesReservation> reservations(Actor actor, long entityId, long orderId) {
        authorizeRead(actor, entityId);
        order(actor, entityId, orderId);
        return List.copyOf(jdbc.query("SELECT id FROM sales_order_reservation WHERE entity_id = ? "
                        + "AND order_id = ? ORDER BY created_at, id",
                (rs, row) -> reservationRow(entityId, rs.getLong(1)), entityId, orderId));
    }

    @Override
    public List<SalesHistory> history(Actor actor, long entityId, long orderId) {
        authorizeRead(actor, entityId);
        order(actor, entityId, orderId);
        return List.copyOf(jdbc.query("SELECT 'ORDER' AS document_type, order_id AS document_id, "
                        + "from_status, to_status, note, changed_by, changed_at FROM sales_order_history "
                        + "WHERE entity_id = ? AND order_id = ? ORDER BY id",
                (rs, row) -> new SalesHistory(rs.getString("document_type"), rs.getLong("document_id"),
                        rs.getString("from_status"), rs.getString("to_status"), rs.getString("note"),
                        rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant()),
                entityId, orderId));
    }

    @Override
    public List<SalesHistory> returnHistory(Actor actor, long entityId, long returnId) {
        authorizeRead(actor, entityId);
        returnHeader(entityId, returnId);
        return List.copyOf(jdbc.query("SELECT 'RETURN' AS document_type, return_id AS document_id, "
                        + "from_status, to_status, note, changed_by, changed_at FROM sales_return_history "
                        + "WHERE entity_id = ? AND return_id = ? ORDER BY id",
                (rs, row) -> new SalesHistory(rs.getString("document_type"), rs.getLong("document_id"),
                        rs.getString("from_status"), rs.getString("to_status"), rs.getString("note"),
                        rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant()),
                entityId, returnId));
    }

    @Override
    public SalesPage<SalesCommission> commissions(Actor actor, long entityId, String text, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String term = text == null ? "" : text.trim();
        String base = " FROM sales_order o WHERE o.entity_id = ? AND "
                + "(LOCATE(LOWER(?), LOWER(o.reference)) > 0 OR LOCATE(LOWER(?), LOWER(o.sales_rep_id)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(o.account_name)) > 0)";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + base, Long.class, entityId, term, term, term);
        List<SalesCommission> entries = jdbc.query("SELECT o.id, o.reference, o.sales_rep_id, o.order_date, "
                        + "o.currency, o.commission_rate, o.commission_estimate, "
                        + "COALESCE((SELECT SUM(l.net_amount * (l.ordered_quantity - l.cancelled_quantity) "
                        + "/ l.ordered_quantity) FROM sales_order_line l "
                        + "WHERE l.entity_id = o.entity_id AND l.order_id = o.id), 0) AS net_amount"
                        + base + " ORDER BY o.order_date DESC, o.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new SalesCommission(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("sales_rep_id"), rs.getDate("order_date").toLocalDate(),
                        rs.getString("currency"), money(rs.getBigDecimal("net_amount")),
                        rs.getBigDecimal("commission_rate"), rs.getBigDecimal("commission_estimate")),
                entityId, term, term, term, size, (long) page * size);
        return new SalesPage<>(entries, total == null ? 0 : total,
                total != null && (long) (page + 1) * size < total && page < MAX_PAGE);
    }

    @Override
    public SalesPage<SalesBillingLine> billingCandidates(Actor actor, long entityId, String text,
                                                          int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String term = text == null ? "" : text.trim();
        String base = " FROM sales_order_line l JOIN sales_order o ON o.entity_id = l.entity_id "
                + "AND o.id = l.order_id WHERE l.entity_id = ? AND l.shipped_quantity > l.invoiced_quantity "
                + "AND (LOCATE(LOWER(?), LOWER(o.reference)) > 0 OR LOCATE(LOWER(?), LOWER(o.account_name)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + base, Long.class, entityId, term, term, term);
        List<SalesBillingLine> entries = jdbc.query("SELECT o.id AS order_id, o.reference, o.account_id, "
                        + "o.account_name, l.line_number, l.sku_id, l.sku_code, l.shipped_quantity, "
                        + "l.invoiced_quantity, l.ordered_quantity, l.cancelled_quantity, l.unit_price, o.currency"
                        + base + " ORDER BY o.order_date, o.id, l.line_number LIMIT ? OFFSET ?",
                (rs, row) -> new SalesBillingLine(rs.getLong("order_id"), rs.getString("reference"),
                        rs.getLong("account_id"), rs.getString("account_name"), rs.getInt("line_number"),
                        rs.getLong("sku_id"), rs.getString("sku_code"), rs.getBigDecimal("shipped_quantity"),
                        rs.getBigDecimal("invoiced_quantity"),
                        rs.getBigDecimal("shipped_quantity").subtract(rs.getBigDecimal("invoiced_quantity")),
                        rs.getBigDecimal("unit_price"), rs.getString("currency")),
                entityId, term, term, term, size + 1, (long) page * size);
        boolean hasNext = entries.size() > size && page < MAX_PAGE;
        return new SalesPage<>(entries.subList(0, Math.min(size, entries.size())),
                total == null ? 0 : total, hasNext);
    }

    @Override
    @Transactional
    public void recordInvoicedQuantity(Actor actor, long entityId, String sourceKey, long orderId,
                                       int lineNumber, BigDecimal requestedQuantity) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockOrder(entityId, orderId);
        String key = code(sourceKey, 60, "invoice retry key");
        BigDecimal quantity = positiveQuantity(requestedQuantity, "invoiced quantity");
        Long prior = jdbc.query("SELECT id FROM sales_invoice_allocation WHERE entity_id = ? "
                        + "AND source_key = ? AND order_id = ? AND line_number = ?",
                (rs, row) -> rs.getLong(1), entityId, key, orderId, lineNumber).stream().findFirst().orElse(null);
        if (prior != null) {
            BigDecimal oldQuantity = jdbc.queryForObject("SELECT quantity FROM sales_invoice_allocation "
                    + "WHERE entity_id = ? AND id = ?", BigDecimal.class, entityId, prior);
            if (oldQuantity.compareTo(quantity) == 0) {
                return;
            }
            throw new IllegalArgumentException("Invoice retry key already records a different quantity.");
        }
        SalesOrder order = order(actor, entityId, orderId);
        SalesOrderLine line = requireLine(entityId, orderId, lineNumber);
        BigDecimal billable = line.shippedQuantity().subtract(line.invoicedQuantity());
        if (quantity.compareTo(billable) > 0) {
            throw new IllegalArgumentException("Invoice quantity exceeds shipped, unbilled quantity.");
        }
        insertId("INSERT INTO sales_invoice_allocation (entity_id, source_key, order_id, line_number, "
                        + "quantity, allocated_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, key, orderId, lineNumber, quantity, actor.id());
        jdbc.update("UPDATE sales_order_line SET invoiced_quantity = invoiced_quantity + ? "
                        + "WHERE entity_id = ? AND order_id = ? AND line_number = ?",
                quantity, entityId, orderId, lineNumber);
        appendOrderHistory(actor, entityId, orderId, order.status(), order.status(),
                "Receivables invoiced " + quantity.toPlainString() + " units of line " + lineNumber + ".");
        audit(actor, "Sales billing quantity recorded: " + order.reference() + " line " + lineNumber);
    }

    private long createHeader(Actor actor, long entityId, String reference, String hash, CrmAccount account,
                              String currency, LocalDate orderDate, long priceBookId, String sourceType,
                              Long quotationId, Integer quotationRevision, Long conversionId, int lineCount) {
        return createHeader(actor, entityId, reference, hash, account, account.reference(), account.name(), currency,
                orderDate, priceBookId, sourceType, quotationId, quotationRevision, conversionId, lineCount);
    }

    private long createHeader(Actor actor, long entityId, String reference, String hash, CrmAccount account,
                              String accountReference, String accountName, String currency, LocalDate orderDate,
                              long priceBookId, String sourceType, Long quotationId,
                              Integer quotationRevision, Long conversionId, int lineCount) {
        if (lineCount < 1 || lineCount > 40) {
            throw new IllegalArgumentException("A sales order must contain 1–40 lines.");
        }
        BigDecimal rate = configuredCommissionRate(entityId);
        long evidenceWatermark = nextPromiseEvidenceWatermark();
        return insertId("INSERT INTO sales_order (entity_id, reference, payload_hash, account_id, "
                        + "promise_evidence_watermark, account_reference, account_name, status, currency, "
                        + "order_date, price_book_id, "
                        + "source_type, channel_origin, quotation_id, quotation_revision, quotation_conversion_id, "
                        + "credit_status, sales_rep_id, commission_rate, commission_estimate, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)",
                entityId, reference, hash, account.id(), evidenceWatermark, accountReference, accountName, currency,
                orderDate, priceBookId, sourceType, channelOrigin(sourceType).name(), quotationId,
                quotationRevision, conversionId,
                account.creditStatus().name(), actor.id(), rate, actor.id());
    }

    private SalesOrderChannelOrigin channelOrigin(String sourceType) {
        return switch (sourceType) {
            case "DIRECT" -> SalesOrderChannelOrigin.DIRECT;
            case "QUOTE" -> SalesOrderChannelOrigin.QUOTATION;
            case "CHECKOUT" -> SalesOrderChannelOrigin.STOREFRONT_CHECKOUT;
            default -> SalesOrderChannelOrigin.UNCLASSIFIED;
        };
    }

    private void insertLine(long entityId, long orderId, int lineNumber, CatalogSku sku,
                            BigDecimal originalQuantity, BigDecimal orderedQuantity, BigDecimal unitPrice,
                            LineAmounts amounts, String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                            String priceSource, String negotiationReason, Integer quotationLineNumber) {
        jdbc.update("INSERT INTO sales_order_line (entity_id, order_id, line_number, sku_id, sku_code, "
                        + "description, unit_code, original_quantity, ordered_quantity, unit_price, subtotal, "
                        + "discount, net_amount, tax_amount, gross_amount, tax_category, tax_rate, tax_inclusive, "
                        + "price_source, negotiation_reason, quotation_line_number) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, orderId, lineNumber, sku.id(), sku.sku(), sku.name(), sku.unitCode(),
                originalQuantity, orderedQuantity, unitPrice, amounts.subtotal(), amounts.discount(),
                amounts.net(), amounts.tax(), amounts.gross(), taxCategory, taxRate, taxInclusive,
                priceSource, negotiationReason, quotationLineNumber);
    }

    private void insertCheckoutOrderLine(long entityId, long orderId, CatalogSku sku,
                                         SalesCheckoutOrderLineRequest source, LineAmounts amounts) {
        jdbc.update("INSERT INTO sales_order_line (entity_id, order_id, line_number, sku_id, sku_code, "
                        + "description, unit_code, original_quantity, ordered_quantity, unit_price, subtotal, "
                        + "discount, net_amount, tax_amount, gross_amount, tax_category, tax_rate, tax_inclusive, "
                        + "price_source, negotiation_reason, quotation_line_number) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PRICING', NULL, NULL)",
                entityId, orderId, source.lineNumber(), sku.id(), source.skuCode(), source.description(),
                source.unitCode(), source.quantity(), source.quantity(), source.targetEffectiveUnitPrice(),
                amounts.subtotal(), amounts.discount(), amounts.net(), amounts.tax(), amounts.gross(),
                source.taxCategory(), source.taxRatePercent(), source.taxInclusive());
    }

    private void insertCheckoutSource(long entityId, long orderId, SalesCheckoutOrderRequest source) {
        SalesOrderAddressSnapshot billTo = source.billTo();
        SalesOrderAddressSnapshot shipTo = source.shipTo();
        SalesShippingSnapshot shipping = source.shipping();
        Object[] values = {
                entityId, orderId, source.sourceCheckoutId(), source.sourceActorId(), source.sourceSnapshotVersion(),
                source.accountId(), source.accountReference(), source.accountName(), source.priceBookId(),
                source.pricedOn(), source.sourceCurrency(), source.currency(), source.functionalCurrency(),
                source.fxRate(), source.fxAsOf(),
                billTo.sourceCrmAddressId(), billTo.sourceCrmRevision(), billTo.line1(), billTo.line2(),
                billTo.city(), billTo.region(), billTo.postalCode(), billTo.countryCode(),
                shipTo.sourceCrmAddressId(), shipTo.sourceCrmRevision(), shipTo.line1(), shipTo.line2(),
                shipTo.city(), shipTo.region(), shipTo.postalCode(), shipTo.countryCode(),
                shipping.optionCode(), shipping.methodCode(), shipping.description(),
                shipping.sourceNet(), shipping.sourceTax(), shipping.sourceGross(), shipping.netAmount(),
                shipping.taxAmount(), shipping.grossAmount(), shipping.taxCategory(), shipping.taxRuleId(),
                shipping.taxRatePercent(), shipping.taxInclusive(),
                source.sourceMerchandiseNet(), source.sourceMerchandiseTax(), source.sourceMerchandiseGross(),
                source.sourceTotal(), source.merchandiseNet(), source.merchandiseTax(),
                source.merchandiseGross(), source.total()
        };
        String columns = "entity_id, order_id, source_checkout_id, source_actor_id, source_snapshot_version, "
                + "account_id, account_reference, account_name, price_book_id, priced_on, source_currency, "
                + "currency, functional_currency, fx_rate, fx_as_of, bill_to_address_id, bill_to_revision, "
                + "bill_to_line1, bill_to_line2, bill_to_city, bill_to_region, bill_to_postal_code, "
                + "bill_to_country_code, ship_to_address_id, ship_to_revision, ship_to_line1, ship_to_line2, "
                + "ship_to_city, ship_to_region, ship_to_postal_code, ship_to_country_code, shipping_option_code, "
                + "shipping_method_code, shipping_description, shipping_source_net, shipping_source_tax, "
                + "shipping_source_gross, shipping_net, shipping_tax, shipping_gross, shipping_tax_category, "
                + "shipping_tax_rule_id, shipping_tax_rate, shipping_tax_inclusive, source_merchandise_net, "
                + "source_merchandise_tax, source_merchandise_gross, source_total, merchandise_net, "
                + "merchandise_tax, merchandise_gross, total";
        int inserted = jdbc.update("INSERT INTO sales_order_checkout_source (" + columns + ") VALUES ("
                + placeholders(values.length) + ")", values);
        if (inserted != 1) {
            throw new IllegalStateException("Checkout source snapshot was not persisted.");
        }
    }

    private void insertCheckoutSourceLines(long entityId, long orderId,
                                           List<SalesCheckoutOrderLineRequest> lines) {
        String columns = "entity_id, order_id, line_number, sku_id, sku_code, description, unit_code, quantity, "
                + "source_base_unit_price, source_effective_unit_price, source_subtotal, "
                + "source_promotion_discount, source_coupon_discount, source_discount, source_net_amount, "
                + "source_tax_amount, source_gross_amount, target_base_unit_price, target_effective_unit_price, "
                + "target_subtotal, target_discount, tax_category, tax_rule_id, tax_rate, tax_inclusive, "
                + "promotion_code, coupon_code";
        for (SalesCheckoutOrderLineRequest line : lines) {
            Object[] values = {
                    entityId, orderId, line.lineNumber(), line.skuId(), line.skuCode(), line.description(),
                    line.unitCode(), line.quantity(), line.sourceBaseUnitPrice(), line.sourceEffectiveUnitPrice(),
                    line.sourceSubtotal(), line.sourcePromotionDiscount(), line.sourceCouponDiscount(),
                    line.sourceDiscount(), line.sourceNetAmount(), line.sourceTaxAmount(), line.sourceGrossAmount(),
                    line.targetBaseUnitPrice(), line.targetEffectiveUnitPrice(), line.targetSubtotal(),
                    line.targetDiscount(), line.taxCategory(), line.taxRuleId(), line.taxRatePercent(),
                    line.taxInclusive(), line.promotionCode(), line.couponCode()
            };
            int inserted = jdbc.update("INSERT INTO sales_order_checkout_source_line (" + columns + ") VALUES ("
                    + placeholders(values.length) + ")", values);
            if (inserted != 1) {
                throw new IllegalStateException("Checkout source line snapshot was not persisted.");
            }
        }
    }

    private Long existingOrderId(long entityId, String reference, String hash, String sourceType) {
        List<Long> matches = jdbc.query("SELECT id FROM sales_order WHERE entity_id = ? AND reference = ? "
                        + "AND payload_hash = ? AND source_type = ?",
                (rs, row) -> rs.getLong(1), entityId, reference, hash, sourceType);
        if (!matches.isEmpty()) {
            return matches.getFirst();
        }
        boolean occupied = Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM sales_order "
                + "WHERE entity_id = ? AND reference = ?)", Boolean.class, entityId, reference));
        if (occupied) {
            throw new IllegalArgumentException("Sales order reference already belongs to a different request.");
        }
        return null;
    }

    private CheckoutOrder existingCheckoutOrder(long entityId, long sourceCheckoutId) {
        return jdbc.query("SELECT o.id, o.reference, o.payload_hash FROM sales_order_checkout_source s "
                        + "JOIN sales_order o ON o.entity_id = s.entity_id AND o.id = s.order_id "
                        + "WHERE s.entity_id = ? AND s.source_checkout_id = ?",
                (rs, row) -> new CheckoutOrder(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("payload_hash")), entityId, sourceCheckoutId).stream().findFirst().orElse(null);
    }

    private OrderHeader header(long entityId, long orderId) {
        return jdbc.query("SELECT * FROM sales_order WHERE entity_id = ? AND id = ?",
                        (rs, row) -> new OrderHeader(rs.getLong("id"), rs.getLong("entity_id"),
                                rs.getString("reference"), rs.getLong("account_id"), rs.getString("account_name"),
                                SalesOrderStatus.valueOf(rs.getString("status")), rs.getString("currency"),
                                rs.getDate("order_date").toLocalDate(), rs.getLong("price_book_id"),
                                nullableLong(rs, "quotation_id"), nullableInteger(rs, "quotation_revision"),
                                nullableLong(rs, "quotation_conversion_id"), rs.getString("credit_status"),
                                rs.getString("hold_reason"), rs.getString("sales_rep_id"),
                                rs.getBigDecimal("commission_rate"), rs.getBigDecimal("commission_estimate"),
                                rs.getTimestamp("created_at").toInstant()),
                        entityId, orderId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Sales order not found."));
    }

    private SalesOrderLine requireLine(long entityId, long orderId, int lineNumber) {
        if (lineNumber < 1) {
            throw new IllegalArgumentException("Sales order line number must be positive.");
        }
        return jdbc.query("SELECT * FROM sales_order_line WHERE entity_id = ? AND order_id = ? "
                        + "AND line_number = ?",
                (rs, row) -> lineRow(rs), entityId, orderId, lineNumber).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Sales order line not found."));
    }

    private SalesOrderLine lineRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        BigDecimal ordered = rs.getBigDecimal("ordered_quantity");
        BigDecimal reserved = rs.getBigDecimal("reserved_quantity");
        BigDecimal shipped = rs.getBigDecimal("shipped_quantity");
        BigDecimal cancelled = rs.getBigDecimal("cancelled_quantity");
        BigDecimal backorder = ordered.subtract(reserved).subtract(shipped).subtract(cancelled);
        return new SalesOrderLine(rs.getInt("line_number"), rs.getLong("sku_id"), rs.getString("sku_code"),
                rs.getString("description"), rs.getString("unit_code"), rs.getBigDecimal("original_quantity"),
                ordered, reserved, shipped, cancelled, rs.getBigDecimal("returned_quantity"),
                rs.getBigDecimal("invoiced_quantity"), backorder.max(BigDecimal.ZERO),
                rs.getBigDecimal("unit_price"), rs.getBigDecimal("subtotal"), rs.getBigDecimal("discount"),
                rs.getBigDecimal("net_amount"), rs.getBigDecimal("tax_amount"), rs.getBigDecimal("gross_amount"),
                rs.getString("tax_category"), rs.getBigDecimal("tax_rate"), rs.getBoolean("tax_inclusive"),
                rs.getString("price_source"), rs.getString("negotiation_reason"),
                nullableInteger(rs, "quotation_line_number"));
    }

    private SalesPage<SalesOrder> orderPage(Actor actor, long entityId, List<Long> ids,
                                             long total, int page, int size) {
        boolean hasNext = ids.size() > size && page < MAX_PAGE;
        List<SalesOrder> entries = ids.subList(0, Math.min(size, ids.size())).stream()
                .map(id -> order(actor, entityId, id)).toList();
        return new SalesPage<>(entries, total, hasNext);
    }

    private SalesReservation reservationRow(long entityId, long reservationId) {
        return jdbc.query("SELECT * FROM sales_order_reservation WHERE entity_id = ? AND id = ?",
                        (rs, row) -> new SalesReservation(rs.getLong("id"), rs.getLong("order_id"),
                                rs.getInt("line_number"), rs.getLong("inventory_reservation_id"),
                                rs.getString("request_key"), rs.getBigDecimal("quantity"), rs.getString("status"),
                                rs.getString("fulfillment_key"), nullableLong(rs, "inventory_movement_id"),
                                rs.getTimestamp("created_at").toInstant()),
                        entityId, reservationId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Sales reservation not found."));
    }

    private void releaseReservationLocked(Actor actor, long entityId, SalesReservation reservation, String reason) {
        if (!reservation.status().equals("ACTIVE")) {
            throw new IllegalArgumentException("Only an active sales reservation can be released.");
        }
        inventory.releaseReservation(actor, entityId, reservation.inventoryReservationId(), reason);
        int updated = jdbc.update("UPDATE sales_order_line SET reserved_quantity = reserved_quantity - ? "
                        + "WHERE entity_id = ? AND order_id = ? AND line_number = ? AND reserved_quantity >= ?",
                reservation.quantity(), entityId, reservation.orderId(), reservation.lineNumber(),
                reservation.quantity());
        if (updated != 1) {
            throw new IllegalStateException("Sales reservation quantity no longer reconciles with its order line.");
        }
        jdbc.update("UPDATE sales_order_reservation SET status = 'RELEASED' "
                        + "WHERE entity_id = ? AND id = ? AND status = 'ACTIVE'",
                entityId, reservation.id());
    }

    private SalesOrderStatus refreshStatus(Actor actor, long entityId, long orderId) {
        OrderHeader header = header(entityId, orderId);
        if (header.status() == SalesOrderStatus.DRAFT || header.status() == SalesOrderStatus.ON_HOLD) {
            return header.status();
        }
        List<SalesOrderLine> lines = jdbc.query("SELECT * FROM sales_order_line WHERE entity_id = ? "
                        + "AND order_id = ? ORDER BY line_number",
                (rs, row) -> lineRow(rs), entityId, orderId);
        BigDecimal ordered = sum(lines, SalesOrderLine::orderedQuantity);
        BigDecimal reserved = sum(lines, SalesOrderLine::reservedQuantity);
        BigDecimal shipped = sum(lines, SalesOrderLine::shippedQuantity);
        BigDecimal cancelled = sum(lines, SalesOrderLine::cancelledQuantity);
        BigDecimal remaining = ordered.subtract(shipped).subtract(cancelled);
        SalesOrderStatus target;
        if (remaining.signum() == 0) {
            target = shipped.signum() == 0 ? SalesOrderStatus.CANCELLED
                    : cancelled.signum() == 0 ? SalesOrderStatus.FULFILLED
                    : SalesOrderStatus.PARTIALLY_CANCELLED;
        } else if (shipped.signum() > 0) {
            target = SalesOrderStatus.PARTIALLY_FULFILLED;
        } else if (reserved.signum() == 0) {
            target = SalesOrderStatus.OPEN;
        } else if (reserved.compareTo(remaining) == 0) {
            target = SalesOrderStatus.READY_TO_FULFILL;
        } else {
            target = SalesOrderStatus.PARTIALLY_RESERVED;
        }
        if (target != header.status()) {
            jdbc.update("UPDATE sales_order SET status = ?, version = version + 1 WHERE entity_id = ? AND id = ?",
                    target.name(), entityId, orderId);
        }
        return target;
    }

    private void recalculateCommission(long entityId, long orderId) {
        OrderHeader header = header(entityId, orderId);
        BigDecimal net = commissionNet(entityId, orderId);
        BigDecimal estimate = money(net.multiply(header.commissionRate())
                .divide(new BigDecimal("100"), MathContext.DECIMAL128));
        jdbc.update("UPDATE sales_order SET commission_estimate = ? WHERE entity_id = ? AND id = ?",
                estimate, entityId, orderId);
    }

    private BigDecimal commissionNet(long entityId, long orderId) {
        List<SalesOrderLine> lines = jdbc.query("SELECT * FROM sales_order_line WHERE entity_id = ? "
                        + "AND order_id = ? ORDER BY line_number",
                (rs, row) -> lineRow(rs), entityId, orderId);
        BigDecimal net = BigDecimal.ZERO;
        for (SalesOrderLine line : lines) {
            BigDecimal active = line.orderedQuantity().subtract(line.cancelledQuantity())
                    .divide(line.orderedQuantity(), MathContext.DECIMAL128);
            net = net.add(line.netAmount().multiply(active));
        }
        return net;
    }

    private BigDecimal configuredCommissionRate(long entityId) {
        return jdbc.query("SELECT commission_rate FROM sales_settings WHERE entity_id = ?",
                (rs, row) -> rs.getBigDecimal(1), entityId).stream().findFirst().orElse(DEFAULT_COMMISSION);
    }

    private ReturnHeader returnHeader(long entityId, long returnId) {
        return jdbc.query("SELECT * FROM sales_return_authorization WHERE entity_id = ? AND id = ?",
                        (rs, row) -> new ReturnHeader(rs.getLong("id"), rs.getLong("order_id"),
                                rs.getString("reference"), rs.getString("source_key"),
                                SalesReturnStatus.valueOf(rs.getString("status")), rs.getString("reason"),
                                rs.getString("decision_reason"), rs.getTimestamp("created_at").toInstant()),
                        entityId, returnId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Sales return authorization not found."));
    }

    private BigDecimal authorizedReturns(long entityId, long orderId, int lineNumber) {
        BigDecimal amount = jdbc.queryForObject("SELECT COALESCE(SUM(rl.authorized_quantity), 0) "
                        + "FROM sales_return_line rl JOIN sales_return_authorization r "
                        + "ON r.entity_id = rl.entity_id AND r.id = rl.return_id "
                        + "WHERE rl.entity_id = ? AND rl.order_id = ? AND rl.line_number = ? "
                        + "AND r.status IN ('REQUESTED', 'APPROVED')",
                BigDecimal.class, entityId, orderId, lineNumber);
        return amount == null ? BigDecimal.ZERO : amount;
    }

    private BigDecimal authorizedReturnsExcluding(long entityId, long orderId, int lineNumber, long returnId) {
        BigDecimal amount = jdbc.queryForObject("SELECT COALESCE(SUM(rl.authorized_quantity), 0) "
                        + "FROM sales_return_line rl JOIN sales_return_authorization r "
                        + "ON r.entity_id = rl.entity_id AND r.id = rl.return_id "
                        + "WHERE rl.entity_id = ? AND rl.order_id = ? AND rl.line_number = ? "
                        + "AND r.id <> ? AND r.status IN ('REQUESTED', 'APPROVED')",
                BigDecimal.class, entityId, orderId, lineNumber, returnId);
        return amount == null ? BigDecimal.ZERO : amount;
    }

    private void appendOrderHistory(Actor actor, long entityId, long orderId,
                                    SalesOrderStatus from, SalesOrderStatus to, String note) {
        appendOrderHistory(actor, entityId, orderId, from, to, note, clock.instant());
    }

    private void appendOrderHistory(Actor actor, long entityId, long orderId,
                                    SalesOrderStatus from, SalesOrderStatus to, String note, Instant eventAt) {
        long cohortWatermark = nextSubmittedOrderCohortWatermark();
        jdbc.update("INSERT INTO sales_order_history (entity_id, order_id, from_status, to_status, note, changed_by, "
                        + "cohort_event_at, cohort_watermark) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, orderId, from == null ? null : from.name(), to.name(), note, actor.id(),
                eventAt.atOffset(ZoneOffset.UTC), cohortWatermark);
    }

    private void appendReturnHistory(Actor actor, long entityId, long returnId,
                                     SalesReturnStatus from, SalesReturnStatus to, String note) {
        jdbc.update("INSERT INTO sales_return_history (entity_id, return_id, from_status, to_status, note, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                entityId, returnId, from == null ? null : from.name(), to.name(), note, actor.id());
    }

    private void audit(Actor actor, String message) {
        platform.recordAuditEvent(actor, message);
    }

    private CrmAccount customer(Actor actor, long entityId, long accountId) {
        CrmAccount account = crm.account(actor, entityId, accountId);
        if (account.customerIdentifier() == null || account.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("A current CRM customer account is required.");
        }
        return account;
    }

    private CatalogSku sellableSku(Actor actor, long entityId, long skuId) {
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Only active Catalog SKUs can be ordered.");
        }
        return sku;
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null || entityId < 1) {
            throw new IllegalArgumentException("Actor and legal entity are required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may change sales records.");
        }
        authorizeRead(actor, entityId);
    }

    private void lockEntity(long entityId) {
        List<Long> ids = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
    }

    private long nextPromiseEvidenceWatermark() {
        int updated = jdbc.update("UPDATE sales_order_promise_evidence_watermark "
                + "SET sequence_value = sequence_value + 1 WHERE id = 1");
        if (updated != 1) {
            throw new IllegalStateException("Sales promise-evidence watermark is unavailable.");
        }
        Long watermark = jdbc.queryForObject("SELECT sequence_value FROM sales_order_promise_evidence_watermark "
                + "WHERE id = 1", Long.class);
        if (watermark == null) {
            throw new IllegalStateException("Sales promise-evidence watermark is unavailable.");
        }
        return watermark;
    }

    private long nextSubmittedOrderCohortWatermark() {
        int updated = jdbc.update("UPDATE sales_order_submission_watermark "
                + "SET sequence_value = sequence_value + 1 WHERE id = 1");
        if (updated != 1) {
            throw new IllegalStateException("Sales submitted-order watermark is unavailable.");
        }
        Long watermark = jdbc.queryForObject("SELECT sequence_value FROM sales_order_submission_watermark "
                + "WHERE id = 1", Long.class);
        if (watermark == null) {
            throw new IllegalStateException("Sales submitted-order watermark is unavailable.");
        }
        return watermark;
    }

    private SubmittedOrderCohortSnapshot submittedOrderCohortSnapshot(Actor actor, long entityId,
                                                                        LocalDate startsOn, LocalDate endsOn,
                                                                        String entityTimeZone, OffsetDateTime cutoff,
                                                                        String snapshotToken) {
        if (snapshotToken == null) {
            Instant issuedAt = clock.instant();
            Instant expiresAt;
            try {
                expiresAt = issuedAt.plus(PROMISE_EVIDENCE_TOKEN_TTL);
            } catch (DateTimeException | ArithmeticException ex) {
                throw new IllegalArgumentException("Submitted-order cohort snapshot time is out of range.", ex);
            }
            Long watermark = jdbc.queryForObject("SELECT sequence_value FROM sales_order_submission_watermark "
                    + "WHERE id = 1", Long.class);
            if (watermark == null) {
                throw new IllegalStateException("Sales submitted-order watermark is unavailable.");
            }
            String token = UUID.randomUUID().toString();
            jdbc.update("DELETE FROM sales_order_submission_cohort_snapshot WHERE expires_at <= ?",
                    issuedAt.atOffset(ZoneOffset.UTC));
            int inserted = jdbc.update("INSERT INTO sales_order_submission_cohort_snapshot (token, entity_id, "
                            + "actor_id, actor_role, starts_on, ends_on, entity_time_zone, generated_at, "
                            + "cohort_watermark, issued_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    token, entityId, actor.id(), actor.role().name(), startsOn, endsOn, entityTimeZone, cutoff,
                    watermark, issuedAt.atOffset(ZoneOffset.UTC), expiresAt.atOffset(ZoneOffset.UTC));
            if (inserted != 1) {
                throw new IllegalStateException("Submitted-order cohort snapshot was not persisted.");
            }
            return new SubmittedOrderCohortSnapshot(token, entityId, actor.id(), actor.role().name(), startsOn,
                    endsOn, entityTimeZone, cutoff.toInstant(), watermark, expiresAt);
        }

        String token;
        try {
            UUID parsed = UUID.fromString(snapshotToken);
            token = parsed.toString();
            if (!token.equals(snapshotToken)) {
                throw new IllegalArgumentException("Submitted-order cohort snapshot token is invalid.");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Submitted-order cohort snapshot token is invalid.", ex);
        }
        List<SubmittedOrderCohortSnapshot> snapshots = jdbc.query("SELECT token, entity_id, actor_id, actor_role, "
                        + "starts_on, ends_on, entity_time_zone, generated_at, cohort_watermark, expires_at "
                        + "FROM sales_order_submission_cohort_snapshot WHERE token = ?",
                (rs, row) -> new SubmittedOrderCohortSnapshot(rs.getString("token"), rs.getLong("entity_id"),
                        rs.getString("actor_id"), rs.getString("actor_role"),
                        rs.getDate("starts_on").toLocalDate(), rs.getDate("ends_on").toLocalDate(),
                        rs.getString("entity_time_zone"), rs.getObject("generated_at", OffsetDateTime.class).toInstant(),
                        rs.getLong("cohort_watermark"),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant()), token);
        if (snapshots.isEmpty()) {
            throw new IllegalArgumentException("Submitted-order cohort snapshot token is unknown or expired.");
        }
        SubmittedOrderCohortSnapshot snapshot = snapshots.getFirst();
        if (!snapshot.expiresAt().isAfter(clock.instant())) {
            throw new IllegalArgumentException("Submitted-order cohort snapshot token is unknown or expired.");
        }
        if (snapshot.entityId() != entityId || !snapshot.actorId().equals(actor.id())
                || !snapshot.actorRole().equals(actor.role().name()) || !snapshot.startsOn().equals(startsOn)
                || !snapshot.endsOn().equals(endsOn) || !snapshot.entityTimeZone().equals(entityTimeZone)
                || !snapshot.generatedAt().equals(cutoff.toInstant())) {
            throw new IllegalArgumentException("Submitted-order cohort snapshot token does not match this request.");
        }
        return snapshot;
    }

    private static OffsetDateTime submittedCohortCutoff(Instant generatedAt) {
        if (generatedAt == null) {
            throw new IllegalArgumentException("Submitted-order cohort cutoff is required.");
        }
        try {
            return generatedAt.atOffset(ZoneOffset.UTC);
        } catch (DateTimeException | ArithmeticException ex) {
            throw new IllegalArgumentException("Submitted-order cohort cutoff is out of range.", ex);
        }
    }

    private PromiseEvidenceSnapshot promiseEvidenceSnapshot(Actor actor, long entityId, OffsetDateTime cutoff,
                                                              String snapshotToken) {
        if (snapshotToken == null) {
            Instant issuedAt = clock.instant();
            Instant expiresAt;
            try {
                expiresAt = issuedAt.plus(PROMISE_EVIDENCE_TOKEN_TTL);
            } catch (DateTimeException | ArithmeticException ex) {
                throw new IllegalArgumentException("Sales promise-evidence snapshot time is out of range.", ex);
            }
            Long watermark = jdbc.queryForObject("SELECT sequence_value FROM sales_order_promise_evidence_watermark "
                    + "WHERE id = 1", Long.class);
            if (watermark == null) {
                throw new IllegalStateException("Sales promise-evidence watermark is unavailable.");
            }
            String token = UUID.randomUUID().toString();
            jdbc.update("DELETE FROM sales_order_promise_evidence_snapshot WHERE expires_at <= ?",
                    issuedAt.atOffset(ZoneOffset.UTC));
            int inserted = jdbc.update("INSERT INTO sales_order_promise_evidence_snapshot (token, entity_id, "
                            + "actor_id, actor_role, as_of, promise_evidence_watermark, issued_at, expires_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    token, entityId, actor.id(), actor.role().name(), cutoff, watermark,
                    issuedAt.atOffset(ZoneOffset.UTC), expiresAt.atOffset(ZoneOffset.UTC));
            if (inserted != 1) {
                throw new IllegalStateException("Sales promise-evidence snapshot was not persisted.");
            }
            return new PromiseEvidenceSnapshot(token, entityId, actor.id(), actor.role().name(), cutoff.toInstant(),
                    watermark, expiresAt);
        }

        String token;
        try {
            UUID parsed = UUID.fromString(snapshotToken);
            token = parsed.toString();
            if (!token.equals(snapshotToken)) {
                throw new IllegalArgumentException("Sales promise-evidence snapshot token is invalid.");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Sales promise-evidence snapshot token is invalid.", ex);
        }
        List<PromiseEvidenceSnapshot> snapshots = jdbc.query("SELECT token, entity_id, actor_id, actor_role, as_of, "
                        + "promise_evidence_watermark, expires_at FROM sales_order_promise_evidence_snapshot "
                        + "WHERE token = ?",
                (rs, row) -> new PromiseEvidenceSnapshot(rs.getString("token"), rs.getLong("entity_id"),
                        rs.getString("actor_id"), rs.getString("actor_role"),
                        rs.getObject("as_of", OffsetDateTime.class).toInstant(),
                        rs.getLong("promise_evidence_watermark"),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant()), token);
        if (snapshots.isEmpty()) {
            throw new IllegalArgumentException("Sales promise-evidence snapshot token is unknown or expired.");
        }
        PromiseEvidenceSnapshot snapshot = snapshots.getFirst();
        if (!snapshot.expiresAt().isAfter(clock.instant())) {
            throw new IllegalArgumentException("Sales promise-evidence snapshot token is unknown or expired.");
        }
        if (snapshot.entityId() != entityId || !snapshot.actorId().equals(actor.id())
                || !snapshot.actorRole().equals(actor.role().name()) || !snapshot.asOf().equals(cutoff.toInstant())) {
            throw new IllegalArgumentException("Sales promise-evidence snapshot token does not match this request.");
        }
        return snapshot;
    }

    private static OffsetDateTime promiseEvidenceCutoff(Instant asOf) {
        if (asOf == null) {
            throw new IllegalArgumentException("Sales promise-evidence cutoff is required.");
        }
        try {
            return asOf.atOffset(ZoneOffset.UTC);
        } catch (DateTimeException | ArithmeticException ex) {
            throw new IllegalArgumentException("Sales promise-evidence cutoff is out of range.", ex);
        }
    }

    private void lockOrder(long entityId, long orderId) {
        List<Long> ids = jdbc.query("SELECT id FROM sales_order WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, orderId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Sales order not found.");
        }
    }

    private Long existingCommitmentEvent(long entityId, String requestKey, String requestHash) {
        List<CommitmentReplay> existing = jdbc.query("SELECT id, request_hash FROM sales_order_commitment_event "
                        + "WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> new CommitmentReplay(rs.getLong("id"), rs.getString("request_hash")),
                entityId, requestKey);
        if (existing.isEmpty()) {
            return null;
        }
        CommitmentReplay replay = existing.getFirst();
        if (!requestHash.equals(replay.requestHash())) {
            throw new IllegalArgumentException("Customer commitment retry key already belongs to another request.");
        }
        return replay.id();
    }

    private CommitmentRevision currentCommitmentRevision(long entityId, long orderId) {
        return jdbc.query("SELECT id, revision_number, promised_date, entity_time_zone "
                                + "FROM sales_order_commitment_event WHERE entity_id = ? AND order_id = ? "
                                + "AND event_type IN ('PROMISE', 'AMENDMENT') AND effective = TRUE "
                                + "ORDER BY revision_number DESC LIMIT 1",
                        (rs, row) -> new CommitmentRevision(rs.getLong("id"), rs.getInt("revision_number"),
                                rs.getDate("promised_date").toLocalDate(),
                                ZoneId.of(rs.getString("entity_time_zone"))), entityId, orderId).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("An accepted customer commitment is required."));
    }

    private int nextCommitmentRevision(long entityId, long orderId) {
        Integer revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision_number), 0) + 1 "
                + "FROM sales_order_commitment_event WHERE entity_id = ? AND order_id = ?",
                Integer.class, entityId, orderId);
        return revision == null ? 1 : revision;
    }

    private static Instant promiseDateStart(LocalDate promisedDate, ZoneId timeZone) {
        try {
            return promisedDate.atStartOfDay(timeZone).toInstant();
        } catch (DateTimeException | ArithmeticException ex) {
            throw new IllegalArgumentException("Promised date cannot be represented in its captured time zone.", ex);
        }
    }

    private static Map<Integer, SalesOrderLine> orderLinesByNumber(SalesOrder order) {
        Map<Integer, SalesOrderLine> lines = new HashMap<>();
        for (SalesOrderLine line : order.lines()) {
            lines.put(line.lineNumber(), line);
        }
        return lines;
    }

    private List<SalesOrderPromiseLineRequest> normalizePromiseLines(List<SalesOrderPromiseLineRequest> requests) {
        if (requests == null || requests.isEmpty() || requests.size() > 100) {
            throw new IllegalArgumentException("A commitment amendment needs 1–100 order lines.");
        }
        Map<Integer, SalesOrderPromiseLineRequest> unique = new HashMap<>();
        for (SalesOrderPromiseLineRequest request : requests) {
            if (request == null || request.lineNumber() < 1) {
                throw new IllegalArgumentException("Commitment line numbers must be positive.");
            }
            BigDecimal promised = quantity(request.promisedQuantity(), "promised quantity");
            if (unique.putIfAbsent(request.lineNumber(),
                    new SalesOrderPromiseLineRequest(request.lineNumber(), promised)) != null) {
                throw new IllegalArgumentException("A commitment amendment cannot repeat an order line.");
            }
        }
        List<SalesOrderPromiseLineRequest> normalized = unique.values().stream()
                .sorted((first, second) -> Integer.compare(first.lineNumber(), second.lineNumber()))
                .toList();
        if (normalized.stream().noneMatch(line -> line.promisedQuantity().signum() > 0)) {
            throw new IllegalArgumentException("A commitment amendment must retain positive promised quantity.");
        }
        return normalized;
    }

    private List<SalesOrderCustomerCancellationLineRequest> normalizeCustomerCancellationLines(
            List<SalesOrderCustomerCancellationLineRequest> requests) {
        if (requests == null || requests.isEmpty() || requests.size() > 100) {
            throw new IllegalArgumentException("A customer cancellation needs 1–100 order lines.");
        }
        Map<Integer, SalesOrderCustomerCancellationLineRequest> unique = new HashMap<>();
        for (SalesOrderCustomerCancellationLineRequest request : requests) {
            if (request == null || request.lineNumber() < 1) {
                throw new IllegalArgumentException("Customer cancellation line numbers must be positive.");
            }
            BigDecimal cancelled = positiveQuantity(request.cancelledQuantity(), "customer-cancelled quantity");
            if (unique.putIfAbsent(request.lineNumber(), new SalesOrderCustomerCancellationLineRequest(
                    request.lineNumber(), cancelled)) != null) {
                throw new IllegalArgumentException("A customer cancellation cannot repeat an order line.");
            }
        }
        return unique.values().stream()
                .sorted((first, second) -> Integer.compare(first.lineNumber(), second.lineNumber()))
                .toList();
    }

    private static void validateCompletePromiseLines(List<SalesOrderPromiseLineRequest> requested,
                                                      Map<Integer, SalesOrderLine> orderLines) {
        if (requested.size() != orderLines.size()) {
            throw new IllegalArgumentException("A commitment amendment must include every current order line.");
        }
        for (SalesOrderPromiseLineRequest line : requested) {
            SalesOrderLine orderLine = orderLines.get(line.lineNumber());
            if (orderLine == null || line.promisedQuantity().compareTo(orderLine.orderedQuantity()) > 0) {
                throw new IllegalArgumentException("Amended commitment quantity must match an order line and not "
                        + "exceed its ordered quantity.");
            }
        }
    }

    private void insertCommitmentLine(Actor actor, long entityId, long orderId, long eventId,
                                      SalesOrderLine line, BigDecimal promisedQuantity) {
        BaseUnitSnapshot base = baseUnitSnapshot(actor, entityId, line, promisedQuantity);
        jdbc.update("INSERT INTO sales_order_commitment_line (entity_id, order_id, event_id, line_number, sku_id, "
                        + "sku_code, description, promised_quantity, unit_code, base_quantity, base_unit_code) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, orderId, eventId, line.lineNumber(), line.skuId(), line.skuCode(), line.description(),
                promisedQuantity, line.unitCode(), base.quantity(), base.unitCode());
    }

    private void insertCustomerCancellationLine(Actor actor, long entityId, long orderId, long eventId,
                                                 SalesOrderLine line, BigDecimal cancelledQuantity) {
        BaseUnitSnapshot base = baseUnitSnapshot(actor, entityId, line, cancelledQuantity);
        jdbc.update("INSERT INTO sales_order_customer_cancellation_line (entity_id, order_id, event_id, line_number, "
                        + "sku_id, sku_code, description, cancelled_quantity, net_amount_delta, unit_code, "
                        + "base_quantity, base_unit_code) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, orderId, eventId, line.lineNumber(), line.skuId(), line.skuCode(), line.description(),
                cancelledQuantity, cancellationNetAmountDelta(line, cancelledQuantity), line.unitCode(),
                base.quantity(), base.unitCode());
    }

    private void insertOrderCancellationLine(long entityId, long orderId, long eventId, SalesOrderLine line,
                                             BigDecimal cancelledQuantity, BigDecimal netAmountDelta) {
        jdbc.update("INSERT INTO sales_order_cancellation_line (entity_id, order_id, event_id, line_number, "
                        + "sku_id, sku_code, description, unit_code, cancelled_quantity, net_amount_delta) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, orderId, eventId, line.lineNumber(), line.skuId(), line.skuCode(), line.description(),
                line.unitCode(), cancelledQuantity, netAmountDelta);
    }

    /** Converts an order-line quantity to its Catalog-owned product base unit when that public lookup is available.
     * @param actor authorized reader
     * @param entityId owning legal entity
     * @param line immutable Sales line identity and unit snapshot
     * @param quantity line quantity to convert
     * @return the converted quantity/unit or a pair of null values when Catalog cannot resolve the conversion
     */
    private BaseUnitSnapshot baseUnitSnapshot(Actor actor, long entityId, SalesOrderLine line, BigDecimal quantity) {
        try {
            CatalogSku sku = catalog.sku(actor, entityId, line.skuId());
            var baseUnit = catalog.productBaseUnit(actor, entityId, sku.productId());
            BigDecimal baseQuantity = catalog.convertQuantity(actor, entityId, quantity, line.unitCode(), baseUnit.code());
            return new BaseUnitSnapshot(baseQuantity, baseUnit.code());
        } catch (IllegalArgumentException ex) {
            return BaseUnitSnapshot.unavailable();
        }
    }

    private Map<Integer, BigDecimal> commitmentQuantities(long entityId, long orderId, long eventId) {
        Map<Integer, BigDecimal> quantities = new HashMap<>();
        jdbc.query("SELECT line_number, promised_quantity FROM sales_order_commitment_line "
                        + "WHERE entity_id = ? AND order_id = ? AND event_id = ?",
                (rs, row) -> quantities.put(rs.getInt("line_number"), rs.getBigDecimal("promised_quantity")),
                entityId, orderId, eventId);
        return quantities;
    }

    private Map<Integer, BigDecimal> effectiveCustomerCancellationQuantities(long entityId, long orderId,
                                                                              long revisionId) {
        Map<Integer, BigDecimal> quantities = new HashMap<>();
        jdbc.query("SELECT c.line_number, SUM(c.cancelled_quantity) AS cancelled_quantity "
                        + "FROM sales_order_customer_cancellation_line c JOIN sales_order_commitment_event e "
                        + "ON e.entity_id = c.entity_id AND e.order_id = c.order_id AND e.id = c.event_id "
                        + "WHERE c.entity_id = ? AND c.order_id = ? AND e.previous_revision_id = ? "
                        + "AND e.event_type = 'CUSTOMER_CANCELLATION' AND e.effective = TRUE "
                        + "GROUP BY c.line_number",
                (rs, row) -> quantities.put(rs.getInt("line_number"), rs.getBigDecimal("cancelled_quantity")),
                entityId, orderId, revisionId);
        return quantities;
    }

    private String promiseAmendmentHash(long orderId, LocalDate promisedDate,
                                        List<SalesOrderPromiseLineRequest> lines) {
        StringBuilder payload = new StringBuilder("AMENDMENT|").append(orderId).append('|').append(promisedDate);
        for (SalesOrderPromiseLineRequest line : lines) {
            payload.append('|').append(line.lineNumber()).append(':').append(decimal(line.promisedQuantity()));
        }
        return payloadHash(payload.toString());
    }

    private String customerCancellationHash(long orderId,
                                            List<SalesOrderCustomerCancellationLineRequest> lines) {
        StringBuilder payload = new StringBuilder("CUSTOMER_CANCELLATION|").append(orderId);
        for (SalesOrderCustomerCancellationLineRequest line : lines) {
            payload.append('|').append(line.lineNumber()).append(':').append(decimal(line.cancelledQuantity()));
        }
        return payloadHash(payload.toString());
    }

    /** Calculates the exclusive end of an accepted quote's 30-elapsed-day observation window.
     * @param acceptedQuote source quote with a positive identifier, revision and acceptance instant
     * @return the exclusive observation-window end instant
     * @throws IllegalArgumentException if the accepted quote is incomplete or its window overflows
     */
    private static Instant quoteObservationWindowEnd(AcceptedQuotation acceptedQuote) {
        if (acceptedQuote == null || acceptedQuote.quoteId() < 1 || acceptedQuote.revisionNumber() < 1
                || acceptedQuote.acceptedAt() == null) {
            throw new IllegalArgumentException("A positive quote ID, revision and acceptance instant are required.");
        }
        try {
            return acceptedQuote.acceptedAt().plus(Duration.ofDays(30));
        } catch (DateTimeException | ArithmeticException ex) {
            throw new IllegalArgumentException("Accepted quote is outside the supported 30-day observation range.",
                    ex);
        }
    }

    private void validateSearch(String text, int page, int size) {
        if (text != null && text.length() > 100) {
            throw new IllegalArgumentException("Search text must be at most 100 characters.");
        }
        if (page < 0 || page > MAX_PAGE || size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("Page must be 0–1000 and size must be 1–100.");
        }
    }

    private long validateOrderCountRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("Order-count date range must have non-null, ordered bounds.");
        }
        long rangeDays = ChronoUnit.DAYS.between(from, to) + 1;
        if (rangeDays > MAX_ORDER_COUNT_RANGE_DAYS) {
            throw new IllegalArgumentException("Order-count date range must not exceed 366 calendar days.");
        }
        return rangeDays;
    }

    private List<SalesOrderLineRequest> directLines(List<SalesOrderLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("A direct order needs 1–40 lines.");
        }
        Set<Long> skuIds = new HashSet<>();
        List<SalesOrderLineRequest> normalized = new ArrayList<>();
        for (SalesOrderLineRequest line : lines) {
            if (line == null || line.skuId() < 1 || !skuIds.add(line.skuId())) {
                throw new IllegalArgumentException("Order lines need distinct positive SKU identifiers.");
            }
            BigDecimal quantity = positiveQuantity(line.quantity(), "order quantity");
            if (line.negotiatedUnitPrice() == null) {
                if (line.negotiationReason() != null && !line.negotiationReason().isBlank()) {
                    throw new IllegalArgumentException("A negotiation reason requires a negotiated unit price.");
                }
                normalized.add(new SalesOrderLineRequest(line.skuId(), quantity, null, null));
            } else {
                normalized.add(new SalesOrderLineRequest(line.skuId(), quantity,
                        nonNegative(line.negotiatedUnitPrice(), "negotiated unit price"),
                        required(line.negotiationReason(), 240, "negotiation reason")));
            }
        }
        return List.copyOf(normalized);
    }

    private List<SalesQuoteLineRequest> quoteLines(List<SalesQuoteLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("A quote conversion needs 1–40 lines.");
        }
        Set<Integer> lineNumbers = new HashSet<>();
        List<SalesQuoteLineRequest> normalized = new ArrayList<>();
        for (SalesQuoteLineRequest line : lines) {
            if (line == null || line.lineNumber() < 1 || !lineNumbers.add(line.lineNumber())) {
                throw new IllegalArgumentException("Quote conversion line numbers must be positive and distinct.");
            }
            normalized.add(new SalesQuoteLineRequest(line.lineNumber(),
                    positiveQuantity(line.quantity(), "quote conversion quantity")));
        }
        normalized.sort((left, right) -> Integer.compare(left.lineNumber(), right.lineNumber()));
        return List.copyOf(normalized);
    }

    private List<SalesReturnLineRequest> returnLines(List<SalesReturnLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("A return request needs 1–40 lines.");
        }
        Set<Integer> lineNumbers = new HashSet<>();
        List<SalesReturnLineRequest> normalized = new ArrayList<>();
        for (SalesReturnLineRequest line : lines) {
            if (line == null || line.lineNumber() < 1 || !lineNumbers.add(line.lineNumber())) {
                throw new IllegalArgumentException("Return line numbers must be positive and distinct.");
            }
            normalized.add(new SalesReturnLineRequest(line.lineNumber(),
                    positiveQuantity(line.quantity(), "return quantity")));
        }
        normalized.sort((left, right) -> Integer.compare(left.lineNumber(), right.lineNumber()));
        return List.copyOf(normalized);
    }

    private SalesCheckoutOrderRequest checkoutSourceRequest(Actor actor, SalesCheckoutOrderRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("A complete checkout source is required.");
        }
        if (request.sourceCheckoutId() < 1 || request.accountId() < 1 || request.priceBookId() < 1) {
            throw new IllegalArgumentException("Checkout, customer and price-book identifiers must be positive.");
        }
        String sourceActorId = required(request.sourceActorId(), 40, "source actor ID");
        if (!sourceActorId.equals(actor.id())) {
            throw new IllegalArgumentException("Checkout source must be consumed by its original persona.");
        }
        if (request.sourceSnapshotVersion() != CHECKOUT_SOURCE_VERSION) {
            throw new IllegalArgumentException("Checkout source snapshot version is not supported.");
        }
        String accountReference = snapshotText(request.accountReference(), 40, "source account reference", false);
        String accountName = snapshotText(request.accountName(), 120, "source account name", false);
        LocalDate pricedOn = requiredDate(request.pricedOn(), "checkout pricing date");
        String sourceCurrency = checkoutCurrency(request.sourceCurrency(), "source currency");
        String currency = checkoutCurrency(request.currency(), "target currency");
        String functionalCurrency = checkoutCurrency(request.functionalCurrency(), "functional currency");
        if (!currency.equals(functionalCurrency)) {
            throw new IllegalArgumentException("Checkout target and captured functional currencies must match.");
        }
        BigDecimal fxRate = checkoutRate(request.fxRate());
        LocalDate fxAsOf = request.fxAsOf();
        if (sourceCurrency.equals(currency)) {
            if (fxRate.compareTo(BigDecimal.ONE) != 0 || fxAsOf != null) {
                throw new IllegalArgumentException("Same-currency checkout sources require a unit FX rate and no FX date.");
            }
        } else if (fxAsOf == null || fxAsOf.isAfter(pricedOn)) {
            throw new IllegalArgumentException("Foreign-currency checkout sources require an effective FX date.");
        }

        SalesOrderAddressSnapshot billTo = checkoutAddress(request.billTo(), "billing");
        SalesOrderAddressSnapshot shipTo = checkoutAddress(request.shipTo(), "shipping");
        SalesShippingSnapshot shipping = checkoutShipping(request.shipping());
        List<SalesCheckoutOrderLineRequest> lines = checkoutLines(request.lines());
        BigDecimal sourceMerchandiseNet = checkoutAmount(request.sourceMerchandiseNet(), "source merchandise net");
        BigDecimal sourceMerchandiseTax = checkoutAmount(request.sourceMerchandiseTax(), "source merchandise tax");
        BigDecimal sourceMerchandiseGross = checkoutAmount(request.sourceMerchandiseGross(),
                "source merchandise gross");
        BigDecimal sourceTotal = checkoutAmount(request.sourceTotal(), "source total");
        BigDecimal merchandiseNet = checkoutAmount(request.merchandiseNet(), "target merchandise net");
        BigDecimal merchandiseTax = checkoutAmount(request.merchandiseTax(), "target merchandise tax");
        BigDecimal merchandiseGross = checkoutAmount(request.merchandiseGross(), "target merchandise gross");
        BigDecimal total = checkoutAmount(request.total(), "target total");

        BigDecimal lineNet = ZERO;
        BigDecimal lineTax = ZERO;
        BigDecimal lineGross = ZERO;
        for (SalesCheckoutOrderLineRequest line : lines) {
            if (line.sourceNetAmount().add(line.sourceTaxAmount()).compareTo(line.sourceGrossAmount()) != 0) {
                throw new IllegalArgumentException("Source-currency line net, tax and gross do not reconcile.");
            }
            lineNet = lineNet.add(line.sourceNetAmount());
            lineTax = lineTax.add(line.sourceTaxAmount());
            lineGross = lineGross.add(line.sourceGrossAmount());
        }
        if (lineNet.compareTo(sourceMerchandiseNet) != 0 || lineTax.compareTo(sourceMerchandiseTax) != 0
                || lineGross.compareTo(sourceMerchandiseGross) != 0
                || sourceMerchandiseNet.add(sourceMerchandiseTax).compareTo(sourceMerchandiseGross) != 0
                || sourceTotal.compareTo(sourceMerchandiseGross.add(shipping.sourceGross())) != 0
                || shipping.sourceNet().add(shipping.sourceTax()).compareTo(shipping.sourceGross()) != 0) {
            throw new IllegalArgumentException("Checkout source-currency merchandise or shipping totals are inconsistent.");
        }
        return new SalesCheckoutOrderRequest(request.sourceCheckoutId(), sourceActorId,
                request.sourceSnapshotVersion(), request.accountId(), accountReference, accountName,
                request.priceBookId(), pricedOn, sourceCurrency, currency, functionalCurrency, fxRate, fxAsOf,
                billTo, shipTo, shipping, lines, sourceMerchandiseNet, sourceMerchandiseTax,
                sourceMerchandiseGross, sourceTotal, merchandiseNet, merchandiseTax, merchandiseGross, total);
    }

    private SalesOrderAddressSnapshot checkoutAddress(SalesOrderAddressSnapshot address, String label) {
        if (address == null || address.sourceCrmAddressId() < 1 || address.sourceCrmRevision() < 1) {
            throw new IllegalArgumentException("Checkout " + label + " address identity and revision are required.");
        }
        return new SalesOrderAddressSnapshot(address.sourceCrmAddressId(), address.sourceCrmRevision(),
                snapshotText(address.line1(), 160, label + " address line 1", false),
                snapshotText(address.line2(), 160, label + " address line 2", true),
                snapshotText(address.city(), 120, label + " address city", false),
                snapshotText(address.region(), 120, label + " address region", true),
                snapshotText(address.postalCode(), 40, label + " address postal code", true),
                country(address.countryCode()));
    }

    private SalesShippingSnapshot checkoutShipping(SalesShippingSnapshot shipping) {
        if (shipping == null) {
            throw new IllegalArgumentException("Complete shipping estimate evidence is required.");
        }
        String optionCode = required(shipping.optionCode(), 40, "shipping option code").toUpperCase(Locale.ROOT);
        String methodCode = code(shipping.methodCode(), 40, "shipping method code");
        if (!optionCode.equals("STANDARD_DELIVERY") || !methodCode.equals("DELIVERY")) {
            throw new IllegalArgumentException("Only the captured STANDARD_DELIVERY estimate is supported.");
        }
        String description = snapshotText(shipping.description(), 160, "shipping description", false);
        String taxCategory = snapshotText(shipping.taxCategory(), 30, "shipping tax category", false);
        if (shipping.taxRuleId() < 1) {
            throw new IllegalArgumentException("Shipping tax-rule identity must be positive.");
        }
        return new SalesShippingSnapshot(optionCode, methodCode, description,
                checkoutAmount(shipping.sourceNet(), "source shipping net"),
                checkoutAmount(shipping.sourceTax(), "source shipping tax"),
                checkoutAmount(shipping.sourceGross(), "source shipping gross"),
                checkoutAmount(shipping.netAmount(), "target shipping net"),
                checkoutAmount(shipping.taxAmount(), "target shipping tax"),
                checkoutAmount(shipping.grossAmount(), "target shipping gross"), taxCategory,
                shipping.taxRuleId(), checkoutTaxRate(shipping.taxRatePercent()), shipping.taxInclusive());
    }

    private List<SalesCheckoutOrderLineRequest> checkoutLines(List<SalesCheckoutOrderLineRequest> requested) {
        if (requested == null || requested.isEmpty() || requested.size() > 40) {
            throw new IllegalArgumentException("A checkout order needs 1–40 complete source lines.");
        }
        Set<Long> skuIds = new HashSet<>();
        List<SalesCheckoutOrderLineRequest> lines = new ArrayList<>();
        for (int index = 0; index < requested.size(); index++) {
            SalesCheckoutOrderLineRequest line = requested.get(index);
            if (line == null || line.lineNumber() != index + 1 || line.skuId() < 1
                    || !skuIds.add(line.skuId()) || line.taxRuleId() < 1) {
                throw new IllegalArgumentException("Checkout lines need contiguous numbers and distinct positive SKU/tax IDs.");
            }
            BigDecimal quantity = checkoutQuantity(line.quantity());
            String skuCode = snapshotText(line.skuCode(), 60, "source SKU code", false);
            String description = snapshotText(line.description(), 160, "source item description", false);
            String unitCode = snapshotText(line.unitCode(), 20, "source unit code", false);
            String taxCategory = snapshotText(line.taxCategory(), 30, "line tax category", false);
            String promotionCode = optionalText(line.promotionCode());
            String couponCode = optionalText(line.couponCode());
            if (promotionCode.length() > 40 || couponCode.length() > 40) {
                throw new IllegalArgumentException("Promotion and coupon codes must be at most 40 characters.");
            }
            lines.add(new SalesCheckoutOrderLineRequest(line.lineNumber(), line.skuId(), skuCode, description,
                    unitCode, quantity,
                    checkoutAmount(line.sourceBaseUnitPrice(), "source base unit price"),
                    checkoutAmount(line.sourceEffectiveUnitPrice(), "source effective unit price"),
                    checkoutAmount(line.sourceSubtotal(), "source subtotal"),
                    checkoutAmount(line.sourcePromotionDiscount(), "source promotion discount"),
                    checkoutAmount(line.sourceCouponDiscount(), "source coupon discount"),
                    checkoutAmount(line.sourceDiscount(), "source discount"),
                    checkoutAmount(line.sourceNetAmount(), "source line net"),
                    checkoutAmount(line.sourceTaxAmount(), "source line tax"),
                    checkoutAmount(line.sourceGrossAmount(), "source line gross"),
                    checkoutAmount(line.targetBaseUnitPrice(), "target base unit price"),
                    checkoutAmount(line.targetEffectiveUnitPrice(), "target effective unit price"),
                    checkoutAmount(line.targetSubtotal(), "target subtotal"),
                    checkoutAmount(line.targetDiscount(), "target discount"),
                    checkoutAmount(line.netAmount(), "target line net"),
                    checkoutAmount(line.taxAmount(), "target line tax"),
                    checkoutAmount(line.grossAmount(), "target line gross"), taxCategory,
                    line.taxRuleId(), checkoutTaxRate(line.taxRatePercent()), line.taxInclusive(),
                    promotionCode, couponCode));
        }
        return List.copyOf(lines);
    }

    private BigDecimal checkoutQuantity(BigDecimal value) {
        if (value == null || value.compareTo(new BigDecimal("999.999")) > 0
                || value.stripTrailingZeros().scale() > 3) {
            throw new IllegalArgumentException("Checkout quantity must be positive and within Storefront precision.");
        }
        return positiveQuantity(value, "checkout quantity");
    }

    private BigDecimal checkoutAmount(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(label + " must be non-negative with at most two decimals.");
        }
        BigDecimal normalized = value.setScale(2, RoundingMode.UNNECESSARY);
        if (normalized.precision() > 19) {
            throw new IllegalArgumentException(label + " exceeds the supported currency amount precision.");
        }
        return normalized;
    }

    private BigDecimal checkoutRate(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 8) {
            throw new IllegalArgumentException("Checkout FX rate must be positive with at most eight decimals.");
        }
        BigDecimal normalized = value.setScale(8, RoundingMode.UNNECESSARY);
        if (normalized.precision() > 19) {
            throw new IllegalArgumentException("Checkout FX rate exceeds supported precision.");
        }
        return normalized;
    }

    private BigDecimal checkoutTaxRate(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("Checkout tax rate must be non-negative with at most four decimals.");
        }
        BigDecimal normalized = value.setScale(4, RoundingMode.UNNECESSARY);
        if (normalized.precision() > 9) {
            throw new IllegalArgumentException("Checkout tax rate exceeds supported precision.");
        }
        return normalized;
    }

    private String checkoutCurrency(String value, String label) {
        String normalized = required(value, 3, label).toUpperCase(Locale.ROOT);
        if (normalized.length() != 3) {
            throw new IllegalArgumentException(label + " must be a three-letter ISO currency.");
        }
        try {
            Currency.getInstance(normalized);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(label + " must be a three-letter ISO currency.", ex);
        }
        return normalized;
    }

    private String snapshotText(String value, int maxLength, String label, boolean allowBlank) {
        if (value == null || value.length() > maxLength || !allowBlank && value.isBlank()) {
            throw new IllegalArgumentException(label + " is incomplete or exceeds " + maxLength + " characters.");
        }
        return value;
    }

    private String checkoutPayloadHash(String reference, SalesCheckoutOrderRequest source) {
        List<Object> parts = new ArrayList<>();
        parts.add(reference);
        parts.add(source.sourceCheckoutId());
        parts.add(source.sourceActorId());
        parts.add(source.sourceSnapshotVersion());
        parts.add(source.accountId());
        parts.add(source.accountReference());
        parts.add(source.accountName());
        parts.add(source.priceBookId());
        parts.add(source.pricedOn());
        parts.add(source.sourceCurrency());
        parts.add(source.currency());
        parts.add(source.functionalCurrency());
        parts.add(source.fxRate());
        parts.add(source.fxAsOf());
        appendAddressParts(parts, source.billTo());
        appendAddressParts(parts, source.shipTo());
        SalesShippingSnapshot shipping = source.shipping();
        parts.add(shipping.optionCode());
        parts.add(shipping.methodCode());
        parts.add(shipping.description());
        parts.add(shipping.sourceNet());
        parts.add(shipping.sourceTax());
        parts.add(shipping.sourceGross());
        parts.add(shipping.netAmount());
        parts.add(shipping.taxAmount());
        parts.add(shipping.grossAmount());
        parts.add(shipping.taxCategory());
        parts.add(shipping.taxRuleId());
        parts.add(shipping.taxRatePercent());
        parts.add(shipping.taxInclusive());
        parts.add(source.lines().size());
        for (SalesCheckoutOrderLineRequest line : source.lines()) {
            parts.add(line.lineNumber());
            parts.add(line.skuId());
            parts.add(line.skuCode());
            parts.add(line.description());
            parts.add(line.unitCode());
            parts.add(line.quantity());
            parts.add(line.sourceBaseUnitPrice());
            parts.add(line.sourceEffectiveUnitPrice());
            parts.add(line.sourceSubtotal());
            parts.add(line.sourcePromotionDiscount());
            parts.add(line.sourceCouponDiscount());
            parts.add(line.sourceDiscount());
            parts.add(line.sourceNetAmount());
            parts.add(line.sourceTaxAmount());
            parts.add(line.sourceGrossAmount());
            parts.add(line.targetBaseUnitPrice());
            parts.add(line.targetEffectiveUnitPrice());
            parts.add(line.targetSubtotal());
            parts.add(line.targetDiscount());
            parts.add(line.netAmount());
            parts.add(line.taxAmount());
            parts.add(line.grossAmount());
            parts.add(line.taxCategory());
            parts.add(line.taxRuleId());
            parts.add(line.taxRatePercent());
            parts.add(line.taxInclusive());
            parts.add(line.promotionCode());
            parts.add(line.couponCode());
        }
        parts.add(source.sourceMerchandiseNet());
        parts.add(source.sourceMerchandiseTax());
        parts.add(source.sourceMerchandiseGross());
        parts.add(source.sourceTotal());
        parts.add(source.merchandiseNet());
        parts.add(source.merchandiseTax());
        parts.add(source.merchandiseGross());
        parts.add(source.total());
        StringBuilder canonical = new StringBuilder("CHECKOUT");
        for (Object part : parts) {
            String value = part instanceof BigDecimal amount ? decimal(amount) : part == null ? null : part.toString();
            if (value == null) {
                canonical.append("-1:");
            } else {
                canonical.append(value.length()).append(':').append(value);
            }
        }
        return payloadHash(canonical.toString());
    }

    private void appendAddressParts(List<Object> parts, SalesOrderAddressSnapshot address) {
        parts.add(address.sourceCrmAddressId());
        parts.add(address.sourceCrmRevision());
        parts.add(address.line1());
        parts.add(address.line2());
        parts.add(address.city());
        parts.add(address.region());
        parts.add(address.postalCode());
        parts.add(address.countryCode());
    }

    private BigDecimal positiveQuantity(BigDecimal value, String label) {
        BigDecimal normalized = quantity(value, label);
        if (normalized.signum() <= 0) {
            throw new IllegalArgumentException(label + " must be positive.");
        }
        return normalized;
    }

    private BigDecimal quantity(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.precision() > 19
                || value.stripTrailingZeros().scale() > 6) {
            throw new IllegalArgumentException(label + " must be a non-negative quantity with at most six decimals.");
        }
        return value.setScale(6, RoundingMode.UNNECESSARY);
    }

    private BigDecimal nonNegative(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.precision() > 19
                || value.stripTrailingZeros().scale() > 6) {
            throw new IllegalArgumentException(label + " must be non-negative with at most six decimals.");
        }
        return value.setScale(6, RoundingMode.UNNECESSARY);
    }

    private BigDecimal percent(BigDecimal value, String label, BigDecimal maximum) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(maximum) > 0
                || value.scale() > 3) {
            throw new IllegalArgumentException(label + " must be 0–" + maximum + " with at most three decimals.");
        }
        return value.setScale(3, RoundingMode.UNNECESSARY);
    }

    private String code(String value, int maxLength, String label) {
        String normalized = required(value, maxLength, label).toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9][A-Z0-9-]*")) {
            throw new IllegalArgumentException(label + " must contain only letters, digits and hyphens.");
        }
        return normalized;
    }

    private String required(String value, int maxLength, String label) {
        if (value == null) {
            throw new IllegalArgumentException(label + " is required.");
        }
        String normalized = value.trim();
        if (normalized.isEmpty() || normalized.length() > maxLength) {
            throw new IllegalArgumentException(label + " must contain 1–" + maxLength + " characters.");
        }
        return normalized;
    }

    private String country(String value) {
        String normalized = required(value, 2, "country code").toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("Country code must use two letters.");
        }
        return normalized;
    }

    private String optionalText(String value) {
        return value == null ? "" : value.trim();
    }

    private LocalDate requiredDate(LocalDate value, String label) {
        if (value == null) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return value;
    }

    private LineAmounts negotiatedAmounts(BigDecimal quantity, BigDecimal unitPrice,
                                           BigDecimal taxRate, boolean inclusive) {
        BigDecimal extended = money(quantity.multiply(unitPrice));
        BigDecimal fraction = taxRate.divide(new BigDecimal("100"), MathContext.DECIMAL128);
        if (inclusive) {
            BigDecimal net = money(extended.divide(BigDecimal.ONE.add(fraction), MathContext.DECIMAL128));
            BigDecimal tax = extended.subtract(net).setScale(2, RoundingMode.HALF_UP);
            return new LineAmounts(extended, ZERO, net, tax, extended);
        }
        BigDecimal tax = money(extended.multiply(fraction));
        return new LineAmounts(extended, ZERO, extended, tax, extended.add(tax).setScale(2));
    }

    private BigDecimal derivedTaxRate(BigDecimal net, BigDecimal tax) {
        if (net.signum() == 0) {
            return BigDecimal.ZERO.setScale(4);
        }
        return tax.multiply(new BigDecimal("100")).divide(net, 4, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal cancellationNetAmountDelta(SalesOrderLine line, BigDecimal cancelledQuantity) {
        // Use the active-quantity ratio already applied by commissionNet, rounded once to Sales' amount scale.
        return money(line.netAmount().multiply(cancelledQuantity)
                .divide(line.orderedQuantity(), MathContext.DECIMAL128)).negate();
    }

    private String decimal(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private String payloadHash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", ex);
        }
    }

    private String placeholders(int count) {
        return String.join(", ", java.util.Collections.nCopies(count, "?"));
    }

    private String shortHash(String value) {
        return payloadHash(value).substring(0, 32);
    }

    private BigDecimal sum(List<SalesOrderLine> lines,
                           java.util.function.Function<SalesOrderLine, BigDecimal> amount) {
        return lines.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    private Long nullableLong(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        Number value = (Number) rs.getObject(column);
        return value == null ? null : value.longValue();
    }

    private Integer nullableInteger(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        Number value = (Number) rs.getObject(column);
        return value == null ? null : value.intValue();
    }

    private long insertId(String sql, Object... values) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, new String[]{"id"});
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Database did not return a generated identifier.");
        }
        return key.longValue();
    }

    /** Existing commitment request identity and canonical payload hash. */
    private record CommitmentReplay(long id, String requestHash) {}

    /** Persisted token scope and transaction-ordered Sales evidence watermark. */
    private record PromiseEvidenceSnapshot(String token, long entityId, String actorId, String actorRole,
                                           Instant asOf, long watermark, Instant expiresAt) {}

    /** Persisted token scope and transaction-ordered submitted-order cohort watermark. */
    private record SubmittedOrderCohortSnapshot(String token, long entityId, String actorId, String actorRole,
                                                LocalDate startsOn, LocalDate endsOn, String entityTimeZone,
                                                Instant generatedAt, long watermark, Instant expiresAt) {}

    private record SubmittedOrderCohortHeader(long id, String reference, long accountId, String accountReference,
                                              String accountName, String currency, LocalDate orderDate,
                                              Instant firstSubmittedAt, SalesOrderChannelOrigin channelOrigin,
                                              SalesOrderStatus status) {}

    private record SubmittedOrderCohortLineRow(long orderId, SalesSubmittedOrderCohortLine line) {}

    private record SubmittedOrderCohortAdjustmentRow(long orderId,
                                                     SalesSubmittedOrderAdjustment adjustment) {}

    private record OrderCancellationLine(SalesOrderLine line, BigDecimal quantity, BigDecimal netAmountDelta) {}

    /** Catalog conversion captured with a commitment line, or both null when no conversion is available. */
    private record BaseUnitSnapshot(BigDecimal quantity, String unitCode) {
        private static BaseUnitSnapshot unavailable() {
            return new BaseUnitSnapshot(null, null);
        }
    }

    /** Latest effective promise revision used to decide amendment and cancellation timing. */
    private record CommitmentRevision(long id, int revisionNumber, LocalDate promisedDate, ZoneId zone) {}

    private record OrderHeader(long id, long entityId, String reference, long accountId, String accountName,
                               SalesOrderStatus status, String currency, LocalDate orderDate, long priceBookId,
                               Long quotationId, Integer quotationRevision, Long quotationConversionId,
                               String creditStatus, String holdReason, String salesRepId,
                               BigDecimal commissionRate, BigDecimal commissionEstimate, Instant createdAt) {}

    private record CheckoutOrder(long orderId, String reference, String payloadHash) {}

    private record ReturnHeader(long id, long orderId, String reference, String sourceKey,
                                SalesReturnStatus status, String reason, String decisionReason, Instant createdAt) {}

    private record ReturnAmount(SalesOrderLine line, BigDecimal quantity, BigDecimal prior) {}

    private record LineAmounts(BigDecimal subtotal, BigDecimal discount, BigDecimal net,
                               BigDecimal tax, BigDecimal gross) {}
}
