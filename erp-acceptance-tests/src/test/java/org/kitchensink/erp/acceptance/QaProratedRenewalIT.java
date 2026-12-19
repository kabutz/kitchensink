// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingSource;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractStatus;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.subscriptions.api.SubscriptionUsage;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Reconciles a prorated month-end renewal through the posted invoice and ledger after restart. */
class QaProratedRenewalIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate PERIOD_START = LocalDate.of(2032, 1, 31);
    private static final LocalDate RATE_CHANGE_DATE = LocalDate.of(2032, 2, 15);
    private static final LocalDate CANCELLATION_DATE = LocalDate.of(2032, 2, 28);
    private static final LocalDate SCHEDULED_BOUNDARY = LocalDate.of(2032, 2, 29);
    private static final String TAX_CATEGORY = "QA-REC249-VAT";

    /** Verifies independently weighted service days, exclusive tax and durable exactly-once posting. */
    @Test
    void proratedRenewalReconcilesAndReplaysAfterFileDatabaseRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-prorated-renewal").toAbsolutePath();
        MutableClock clock = new MutableClock(PERIOD_START);
        long entityId;
        SubscriptionBillingPreview preview;
        SubscriptionBillingResult billingResult;

        try (ConfigurableApplicationContext context = startDatabase(database, clock)) {
            PlatformService platform = context.getBean(PlatformService.class);
            CrmService crm = context.getBean(CrmService.class);
            PricingService pricing = context.getBean(PricingService.class);
            SubscriptionService subscriptions = context.getBean(SubscriptionService.class);
            ReceivablesService receivables = context.getBean(ReceivablesService.class);
            SubscriptionBillingWorkflowService workflow = context.getBean(SubscriptionBillingWorkflowService.class);

            entityId = platform.legalEntities(ADMIN).getFirst().id();
            if (platform.fiscalPeriodOn(ADMIN, entityId, CANCELLATION_DATE).isEmpty()) {
                platform.createFiscalPeriod(ADMIN, entityId, "QA-REC249-2032",
                        LocalDate.of(2032, 1, 1), LocalDate.of(2032, 12, 31));
            }
            String customerReference = "QA-REC249-CUSTOMER";
            long customerId = crm.createAccount(ADMIN, entityId, customerReference,
                    "Prorated renewal acceptance customer", AccountType.ORGANIZATION,
                    null, "QA-REC249-CUSTOMER-ID", null);
            crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);

            long originalPlanId = subscriptions.createPlan(ADMIN, entityId, "QA-REC249-ORIGINAL",
                    "Original metered plan", new BigDecimal("31.00"), "EUR",
                    new BigDecimal("4"), new BigDecimal("2.50"), BigDecimal.ZERO);
            long upgradedPlanId = subscriptions.createPlan(ADMIN, entityId, "QA-REC249-UPGRADED",
                    "Upgraded metered plan", new BigDecimal("60.00"), "EUR",
                    new BigDecimal("6"), new BigDecimal("3.00"), BigDecimal.ZERO);
            long contractId = subscriptions.createContract(ADMIN, entityId, "QA-REC249-CONTRACT",
                    customerId, originalPlanId, PERIOD_START);

            clock.setDate(RATE_CHANGE_DATE);
            subscriptions.changePlan(ADMIN, entityId, contractId, upgradedPlanId,
                    RATE_CHANGE_DATE, "Mid-cycle metered plan upgrade");
            subscriptions.recordUsage(ADMIN, entityId, contractId, PERIOD_START,
                    "QA-REC249-USAGE-1", new BigDecimal("3"), RATE_CHANGE_DATE.minusDays(1));
            subscriptions.recordUsage(ADMIN, entityId, contractId, PERIOD_START,
                    "QA-REC249-USAGE-2", new BigDecimal("4"), RATE_CHANGE_DATE);
            subscriptions.cancelContract(ADMIN, entityId, contractId,
                    CANCELLATION_DATE, "Cancel on the last inclusive service day");
            assertEquals(SubscriptionContractStatus.CANCELLATION_SCHEDULED,
                    subscriptions.contract(ADMIN, entityId, contractId).status());

            clock.setDate(CANCELLATION_DATE);
            assertEquals(1, subscriptions.previewRenewals(ADMIN, entityId, CANCELLATION_DATE));
            assertEquals(0, subscriptions.previewRenewals(ADMIN, entityId, CANCELLATION_DATE));
            assertEquals(SubscriptionContractStatus.CANCELLED,
                    subscriptions.contract(ADMIN, entityId, contractId).status());
            preview = subscriptions.searchBillingPreviews(ADMIN, entityId,
                    "QA-REC249-CONTRACT", 0, 10).entries().getFirst();

            List<SubscriptionUsage> readings = subscriptions.usage(ADMIN, entityId, contractId, PERIOD_START);
            BigDecimal recordedUsage = readings.stream().map(SubscriptionUsage::quantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(2, readings.size());
            assertMoney("7", recordedUsage);
            assertEquals(PERIOD_START, preview.periodStart());
            assertEquals(CANCELLATION_DATE, preview.periodEnd());
            assertEquals(CANCELLATION_DATE, preview.dueOn());
            assertMoney("7", preview.usageUnits());

            long originalPlanDays = ChronoUnit.DAYS.between(PERIOD_START, RATE_CHANGE_DATE);
            long upgradedPlanDays = ChronoUnit.DAYS.between(RATE_CHANGE_DATE, CANCELLATION_DATE) + 1;
            long scheduledCycleDays = ChronoUnit.DAYS.between(PERIOD_START, SCHEDULED_BOUNDARY);
            assertEquals(15, originalPlanDays);
            assertEquals(14, upgradedPlanDays);
            assertEquals(29, scheduledCycleDays);
            assertEquals(scheduledCycleDays, originalPlanDays + upgradedPlanDays);

            BigDecimal expectedUsage = new BigDecimal("7");
            BigDecimal originalFullCycleCharge = new BigDecimal("31.00").add(
                    expectedUsage.subtract(new BigDecimal("4")).max(BigDecimal.ZERO)
                            .multiply(new BigDecimal("2.50")));
            BigDecimal upgradedFullCycleCharge = new BigDecimal("60.00").add(
                    expectedUsage.subtract(new BigDecimal("6")).max(BigDecimal.ZERO)
                            .multiply(new BigDecimal("3.00")));
            BigDecimal expectedNet = originalFullCycleCharge.multiply(BigDecimal.valueOf(originalPlanDays))
                    .add(upgradedFullCycleCharge.multiply(BigDecimal.valueOf(upgradedPlanDays)))
                    .divide(BigDecimal.valueOf(scheduledCycleDays), 2, RoundingMode.HALF_UP);
            assertMoney("38.50", originalFullCycleCharge);
            assertMoney("63.00", upgradedFullCycleCharge);
            assertMoney("50.33", expectedNet);
            assertMoney("50.33", preview.amount());

            SubscriptionBillingSource source = subscriptions.resolveBillingSource(ADMIN, entityId, preview.id());
            String sourceKey = "SUBSCRIPTION-" + entityId + "-" + preview.id();
            assertEquals(entityId, source.entityId());
            assertEquals(customerId, source.accountId());
            assertEquals(preview, source.preview());
            assertEquals(sourceKey, source.sourceKey());
            assertEquals("PREVIEW", source.preview().status());

            pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "Exclusive acceptance VAT");
            long taxRuleId = pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY,
                    new BigDecimal("20.00"), false, LocalDate.of(2032, 1, 1), LocalDate.of(2032, 12, 31));
            assertEquals(taxRuleId, pricing.taxRule(ADMIN, entityId, TAX_CATEGORY, CANCELLATION_DATE).id());
            assertFalse(pricing.taxRule(ADMIN, entityId, TAX_CATEGORY, CANCELLATION_DATE).inclusive());
            receivables.configurePaymentTerms(ADMIN, entityId, 21);

            billingResult = workflow.billPreview(ADMIN, entityId, preview.id(), "NL", TAX_CATEGORY);
            assertEquals(source, billingResult.source());
            assertEquals(taxRuleId, billingResult.taxRuleId());
            assertPostedAmounts(billingResult.invoice(), customerId, preview, taxRuleId);
            assertInvoiceAndJournalExistOnce(context, entityId, billingResult.invoice());
            assertJournalTotals(context.getBean(AccountingService.class), entityId,
                    billingResult.invoice(), "60.40", "50.33", "10.07");

            assertThrows(IllegalArgumentException.class,
                    () -> workflow.billPreview(ADMIN, entityId, preview.id(), "DE", TAX_CATEGORY));
            assertInvoiceAndJournalExistOnce(context, entityId, billingResult.invoice());
        }

        try (ConfigurableApplicationContext context = startDatabase(database, clock)) {
            SubscriptionBillingWorkflowService workflow = context.getBean(SubscriptionBillingWorkflowService.class);
            SubscriptionBillingResult reloaded = workflow.subscriptionBillingResult(ADMIN, entityId, preview.id());
            assertEquals(billingResult, reloaded);
            assertEquals(billingResult, workflow.billPreview(ADMIN, entityId, preview.id(), "NL", TAX_CATEGORY));
            assertInvoiceAndJournalExistOnce(context, entityId, billingResult.invoice());
            assertJournalTotals(context.getBean(AccountingService.class), entityId,
                    billingResult.invoice(), "60.40", "50.33", "10.07");
        }
    }

    private static void assertPostedAmounts(ReceivableInvoice invoice, long customerId,
                                            SubscriptionBillingPreview preview, long taxRuleId) {
        assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status());
        assertEquals(ReceivableInvoiceSourceType.SUBSCRIPTION, invoice.sourceType());
        assertEquals("SUBSCRIPTION-" + invoice.entityId() + "-" + preview.id(), invoice.sourceKey());
        assertEquals(customerId, invoice.accountId());
        assertEquals("NL", invoice.countryCode());
        assertEquals(preview.currency(), invoice.currency());
        assertEquals(CANCELLATION_DATE, invoice.invoiceDate());
        assertEquals(CANCELLATION_DATE.plusDays(21), invoice.dueDate());
        assertMoney("50.33", invoice.netAmount());
        assertMoney("10.07", invoice.taxAmount());
        assertMoney("60.40", invoice.grossAmount());
        assertMoney("60.40", invoice.openBalance());
        assertEquals(1, invoice.lines().size());
        var line = invoice.lines().getFirst();
        assertEquals(taxRuleId, line.taxRuleId());
        assertEquals(TAX_CATEGORY, line.taxCategory());
        assertMoney("20.00", line.taxRate());
        assertFalse(line.taxInclusive());
        assertMoney("50.33", line.netAmount());
        assertMoney("10.07", line.taxAmount());
        assertMoney("60.40", line.grossAmount());
    }

    private static void assertInvoiceAndJournalExistOnce(ConfigurableApplicationContext context,
                                                         long entityId, ReceivableInvoice invoice) {
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        List<ReceivableInvoice> invoices = receivables.searchInvoices(ADMIN, entityId,
                invoice.reference(), ReceivableInvoiceStatus.POSTED, 0, 10).entries();
        assertEquals(1, invoices.size());
        assertEquals(invoice, invoices.getFirst());
        List<JournalEntry> journals = accounting.searchJournals(ADMIN, entityId,
                invoice.reference(), JournalStatus.POSTED, 0, 10).entries();
        assertEquals(1, journals.size());
        assertEquals(invoice.journalId(), journals.getFirst().id());
    }

    private static void assertJournalTotals(AccountingService accounting, long entityId,
                                            ReceivableInvoice invoice, String gross, String net, String vat) {
        JournalEntry journal = accounting.journal(ADMIN, entityId, invoice.journalId());
        long receivablesId = accounting.requireMappedAccount(ADMIN, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE).id();
        long revenueId = accounting.requireMappedAccount(ADMIN, entityId, AccountRole.REVENUE).id();
        long outputVatId = accounting.requireMappedAccount(ADMIN, entityId, AccountRole.OUTPUT_VAT).id();
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals("CUSTOMER-INVOICE", journal.sourceType());
        assertEquals(invoice.reference(), journal.sourceReference());
        assertEquals(invoice.invoiceDate(), journal.journalDate());
        assertEquals(3, journal.lines().size());
        assertLineAmounts(journal, receivablesId, gross, "0.00");
        assertLineAmounts(journal, revenueId, "0.00", net);
        assertLineAmounts(journal, outputVatId, "0.00", vat);
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney(gross, debits);
        assertMoney(gross, credits);
    }

    private static void assertLineAmounts(JournalEntry journal, long accountId, String debit, String credit) {
        JournalLine line = journal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElseThrow();
        assertMoney(debit, line.debit());
        assertMoney(credit, line.credit());
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static ConfigurableApplicationContext startDatabase(Path database, MutableClock clock)
            throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("storefrontClock", clock);
                    beanFactory.registerSingleton("projectsClock", clock);
                    beanFactory.registerSingleton("subscriptionClock", clock);
                    beanFactory.registerSingleton("assetsClock", clock);
                }))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone = ZoneOffset.UTC;

        private MutableClock(LocalDate date) {
            setDate(date);
        }

        private void setDate(LocalDate date) {
            instant = date.atTime(12, 0).atZone(zone).toInstant();
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId requestedZone) {
            return zone.equals(requestedZone) ? this : Clock.fixed(instant, requestedZone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}