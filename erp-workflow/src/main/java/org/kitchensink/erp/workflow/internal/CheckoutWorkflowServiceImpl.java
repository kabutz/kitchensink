// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderRequest;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderAddressSnapshot;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesShippingSnapshot;
import org.kitchensink.erp.storefront.api.StorefrontAddressSnapshot;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSourceLine;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.CheckoutConsumptionResult;
import org.kitchensink.erp.workflow.api.CheckoutWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Maps complete Storefront source snapshots into Sales and records their single-use Workflow consumption. */
public class CheckoutWorkflowServiceImpl implements CheckoutWorkflowService {
    private static final int SUPPORTED_SOURCE_VERSION = 1;
    private static final int MAX_ORDER_REFERENCE = 30;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final StorefrontService storefront;
    private final SalesService sales;
    private final Clock clock;

    /** Creates the Storefront-to-Sales coordinator.
     * @param jdbc transaction-aware access to Workflow-owned consumption records
     * @param platform entity authorization, functional-currency reads and audit trail
     * @param storefront owner of complete immutable checkout source snapshots
     * @param sales owner of snapshot-preserving Sales orders and Inventory reservations
     * @param clock source of durable consumption timestamps
     */
    public CheckoutWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform, StorefrontService storefront,
                                       SalesService sales, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.storefront = Objects.requireNonNull(storefront);
        this.sales = Objects.requireNonNull(sales);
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
            throw new SecurityException("Only the original administrator persona may consume a checkout.");
        }
    }

    private void requirePositive(long value, String label) {
        if (value < 1) throw new IllegalArgumentException(label + " identifier must be positive.");
    }
}