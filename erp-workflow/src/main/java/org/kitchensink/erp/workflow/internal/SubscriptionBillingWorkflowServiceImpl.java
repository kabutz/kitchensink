// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingSource;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates Subscription preview consumption through Pricing, Receivables and a Workflow-owned result. */
public class SubscriptionBillingWorkflowServiceImpl implements SubscriptionBillingWorkflowService {
    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    private static final int MAX_DESCRIPTION = 160;
    private static final int MAX_CATEGORY = 30;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final PricingService pricing;
    private final ReceivablesService receivables;
    private final SubscriptionService subscriptions;

    /** Creates the cross-module Subscription billing coordinator.
     * @param jdbc shared transaction-aware JDBC access for the Workflow-owned result
     * @param platform entity authorization and functional currency
     * @param pricing invoice-date tax authority
     * @param receivables invoice creation, posting and journal owner
     * @param subscriptions read-only renewal preview and source identity owner
     */
    public SubscriptionBillingWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform,
                                                  PricingService pricing, ReceivablesService receivables,
                                                  SubscriptionService subscriptions) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.pricing = Objects.requireNonNull(pricing);
        this.receivables = Objects.requireNonNull(receivables);
        this.subscriptions = Objects.requireNonNull(subscriptions);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SubscriptionBillingResult billPreview(Actor actor, long entityId, long previewId,
                                                 String countryCode, String taxCategoryCode) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(previewId, "Subscription preview");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        SubscriptionBillingSource source = subscriptions.resolveBillingSource(actor, entityId, previewId);
        validateSource(source, entity, previewId);
        // Serialize first use per entity (the lock every owner module takes), then re-read the stored result.
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
        StoredResult stored = stored(entityId, previewId);
        SubscriptionBillingPreview preview = source.preview();
        if (preview.amount().signum() == 0) {
            if (stored != null) {
                return result(actor, source, stored);
            }
            insert(actor, source, "NO_CHARGE", null, null, null, null);
            return new SubscriptionBillingResult(source, SubscriptionBillingResult.Outcome.NO_CHARGE,
                    null, null, null, null);
        }
        String country = normalizeCountry(countryCode);
        String category = normalizeCategory(taxCategoryCode);
        if (stored != null) {
            if (!country.equals(stored.countryCode()) || !category.equals(stored.taxCategoryCode())) {
                throw new IllegalArgumentException("Subscription billing was already recorded with different tax inputs.");
            }
            return result(actor, source, stored);
        }

        PricingTaxRule rule = exclusiveRule(actor, entity, category, preview.dueOn());
        List<ManualInvoiceLineRequest> lines = List.of(new ManualInvoiceLineRequest(null, description(preview),
                BigDecimal.ONE, representable(preview.amount()), category));
        long invoiceId = receivables.createSubscriptionInvoice(actor, entityId, "SUB-" + previewId,
                source.sourceKey(), source.accountId(), preview.currency(), preview.dueOn(), country, lines);
        ReceivableInvoice invoice = receivables.invoice(actor, entityId, invoiceId);
        verifyInvoice(source, entity, rule, country, category, invoice);
        if (invoice.status() == ReceivableInvoiceStatus.DRAFT) {
            receivables.postInvoice(actor, entityId, invoiceId);
            invoice = receivables.invoice(actor, entityId, invoiceId);
        }
        if (invoice.status() != ReceivableInvoiceStatus.POSTED || invoice.journalId() == null) {
            throw new IllegalStateException("Workflow requires a posted Subscription invoice before recording the result.");
        }
        verifyInvoice(source, entity, rule, country, category, invoice);
        insert(actor, source, "INVOICED", invoiceId, country, category, rule.id());
        return new SubscriptionBillingResult(source, SubscriptionBillingResult.Outcome.INVOICED,
                country, category, rule.id(), invoice);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public SubscriptionBillingResult subscriptionBillingResult(Actor actor, long entityId, long previewId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(previewId, "Subscription preview");
        platform.legalEntity(actor, entityId);
        SubscriptionBillingSource source = subscriptions.resolveBillingSource(actor, entityId, previewId);
        StoredResult stored = stored(entityId, previewId);
        if (stored == null) {
            throw new IllegalArgumentException("Subscription preview has no completed billing outcome.");
        }
        return result(actor, source, stored);
    }

    private SubscriptionBillingResult result(Actor actor, SubscriptionBillingSource source, StoredResult stored) {
        if (!stored.sourceKey().equals(source.sourceKey())
                || stored.amount().compareTo(source.preview().amount()) != 0
                || !stored.invoiceDate().equals(source.preview().dueOn())) {
            throw new IllegalStateException("Stored Subscription billing result does not match its source.");
        }
        if (stored.invoiceId() == null) {
            return new SubscriptionBillingResult(source, SubscriptionBillingResult.Outcome.NO_CHARGE,
                    null, null, null, null);
        }
        ReceivableInvoice invoice = receivables.invoice(actor, source.entityId(), stored.invoiceId());
        return new SubscriptionBillingResult(source, SubscriptionBillingResult.Outcome.INVOICED,
                stored.countryCode(), stored.taxCategoryCode(), stored.taxRuleId(), invoice);
    }

    private PricingTaxRule exclusiveRule(Actor actor, LegalEntity entity, String category, LocalDate invoiceDate) {
        PricingTaxRule rule = pricing.taxRule(actor, entity.id(), category, invoiceDate);
        if (rule == null || rule.id() < 1 || !rule.categoryCode().equals(category)
                || invoiceDate.isBefore(rule.startsOn()) || rule.endsOn() != null && invoiceDate.isAfter(rule.endsOn())) {
            throw new IllegalArgumentException("No matching invoice-date Pricing tax rule exists for the subscription.");
        }
        if (rule.inclusive()) {
            throw new IllegalArgumentException("Subscription amounts are pre-tax and require an exclusive Pricing rule.");
        }
        return rule;
    }

    private void verifyInvoice(SubscriptionBillingSource source, LegalEntity entity, PricingTaxRule rule,
                               String country, String category, ReceivableInvoice invoice) {
        SubscriptionBillingPreview preview = source.preview();
        if (invoice.entityId() != entity.id() || invoice.sourceType() != ReceivableInvoiceSourceType.SUBSCRIPTION
                || invoice.salesOrderId() != null || !source.sourceKey().equals(invoice.sourceKey())
                || invoice.accountId() != source.accountId() || !invoice.currency().equals(entity.currency())
                || !invoice.currency().equals(preview.currency()) || !invoice.invoiceDate().equals(preview.dueOn())
                || !invoice.countryCode().equals(country) || invoice.proForma() || invoice.lines().size() != 1) {
            throw new IllegalStateException("Receivables invoice snapshot does not match the Subscription source.");
        }
        ReceivableInvoiceLine line = invoice.lines().get(0);
        if (line.lineNumber() != 1 || line.skuId() != null || line.taxRuleId() == null || line.taxRuleId() != rule.id()
                || !category.equals(line.taxCategory()) || line.taxInclusive()
                || line.taxRate().compareTo(rule.ratePercent()) != 0
                || line.quantity().compareTo(BigDecimal.ONE) != 0
                || line.unitPrice().compareTo(preview.amount()) != 0
                || line.netAmount().compareTo(preview.amount()) != 0
                || invoice.netAmount().compareTo(preview.amount()) != 0
                || invoice.netAmount().add(invoice.taxAmount()).compareTo(invoice.grossAmount()) != 0) {
            throw new IllegalStateException("Receivables invoice line differs from the Subscription preview.");
        }
    }

    private void validateSource(SubscriptionBillingSource source, LegalEntity entity, long previewId) {
        SubscriptionBillingPreview preview = source.preview();
        if (source.entityId() != entity.id() || preview.id() != previewId || source.accountId() < 1
                || !"PREVIEW".equals(preview.status())
                || !source.sourceKey().equals("SUBSCRIPTION-" + entity.id() + "-" + previewId)
                || !preview.currency().equals(entity.currency())
                || preview.amount().signum() < 0 || preview.amount().scale() > 2) {
            throw new IllegalArgumentException("Subscription preview is not eligible for same-entity invoicing.");
        }
    }

    private String description(SubscriptionBillingPreview preview) {
        String text = "Subscription " + preview.contractReference() + " " + preview.periodStart()
                + " to " + preview.periodEnd();
        if (text.length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException("Subscription invoice description exceeds Receivables limits.");
        }
        return text;
    }

    private String normalizeCountry(String countryCode) {
        String value = countryCode == null ? "" : countryCode.strip().toUpperCase(Locale.ROOT);
        if (!COUNTRY.matcher(value).matches()) {
            throw new IllegalArgumentException("An explicit two-letter invoice country is required.");
        }
        return value;
    }

    private String normalizeCategory(String taxCategoryCode) {
        String value = taxCategoryCode == null ? "" : taxCategoryCode.strip();
        if (value.isEmpty() || value.length() > MAX_CATEGORY) {
            throw new IllegalArgumentException("An explicit Pricing tax category is required.");
        }
        return value;
    }

    private BigDecimal representable(BigDecimal amount) {
        return amount.setScale(6, RoundingMode.UNNECESSARY);
    }

    private StoredResult stored(long entityId, long previewId) {
        return jdbc.query("SELECT source_key, outcome, invoice_id, invoice_date, amount, country_code, "
                        + "tax_category_code, tax_rule_id FROM workflow_subscription_billing "
                        + "WHERE entity_id = ? AND preview_id = ?",
                (rs, row) -> new StoredResult(rs.getString("source_key"), rs.getObject("invoice_id", Long.class),
                        rs.getDate("invoice_date").toLocalDate(), rs.getBigDecimal("amount"),
                        rs.getString("country_code"), rs.getString("tax_category_code"),
                        rs.getObject("tax_rule_id", Long.class)), entityId, previewId)
                .stream().findFirst().orElse(null);
    }

    private void insert(Actor actor, SubscriptionBillingSource source, String outcome, Long invoiceId,
                        String country, String category, Long ruleId) {
        SubscriptionBillingPreview preview = source.preview();
        jdbc.update("INSERT INTO workflow_subscription_billing (entity_id, preview_id, source_key, outcome, "
                        + "invoice_id, invoice_date, currency, amount, country_code, tax_category_code, "
                        + "tax_rule_id, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                source.entityId(), preview.id(), source.sourceKey(), outcome, invoiceId, preview.dueOn(),
                preview.currency(), preview.amount(), country, category, ruleId, actor.id());
    }

    private void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may invoice Subscription previews.");
        }
    }

    private void requirePositive(long identifier, String label) {
        if (identifier < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private record StoredResult(String sourceKey, Long invoiceId, LocalDate invoiceDate, BigDecimal amount,
                                String countryCode, String taxCategoryCode, Long taxRuleId) {}
}
