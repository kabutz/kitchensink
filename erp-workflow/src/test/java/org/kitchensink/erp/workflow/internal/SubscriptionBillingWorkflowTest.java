// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Verifies atomic Subscription-preview-to-Receivables billing, no-charge results, retries and rollback. */
@SpringBootTest(classes = SubscriptionBillingWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SubscriptionBillingWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/subscriptions/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private PricingService pricing;
    @Autowired private SubscriptionService subscriptions;
    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @Autowired private SubscriptionBillingWorkflowService workflow;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long customerId;
    private String currency;
    private String taxCategory;

    /** Registers an isolated file-H2 database and every owner-module migration location. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SubscriptionBillingWorkflowTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates an approved customer, open fiscal years and an exclusive 20% Pricing rule. */
    @BeforeEach
    void setUpFixture() {
        suffix = Integer.toString(RUN.incrementAndGet());
        currency = platform.legalEntity(ADMIN, ENTITY_ID).currency();
        ensurePeriod("SB-FY29", LocalDate.of(2029, 1, 1), LocalDate.of(2029, 12, 31), false);
        ensurePeriod("SB-FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31), false);
        String customerReference = "SBCUST-" + suffix;
        customerId = crm.createAccount(ADMIN, ENTITY_ID, customerReference, "Subscription customer " + suffix,
                AccountType.ORGANIZATION, null, customerReference + "-ID", null);
        crm.setCreditStatus(ADMIN, ENTITY_ID, customerId, CreditStatus.APPROVED);
        taxCategory = "SBTAX" + suffix;
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Subscription tax " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20.00"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
    }

    /** A positive preview becomes one posted SUBSCRIPTION invoice and an exact retry changes nothing. */
    @Test
    void invoicesPreviewOnceAndRetriesExactly() {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        int invoicesBefore = invoiceCount();
        int journalsBefore = journalCount();

        SubscriptionBillingResult result = workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "nl", taxCategory);

        assertTrue(result.invoiced());
        assertEquals("SUBSCRIPTION-" + ENTITY_ID + "-" + preview.id(), result.source().sourceKey());
        assertEquals(ReceivableInvoiceStatus.POSTED, result.invoice().status());
        assertEquals(ReceivableInvoiceSourceType.SUBSCRIPTION, result.invoice().sourceType());
        assertEquals(preview.dueOn(), result.invoice().invoiceDate());
        assertEquals("NL", result.invoice().countryCode());
        assertEquals(customerId, result.invoice().accountId());
        assertEquals(new BigDecimal("36.00"), result.invoice().netAmount());
        assertEquals(new BigDecimal("7.20"), result.invoice().taxAmount());
        assertEquals(new BigDecimal("43.20"), result.invoice().grossAmount());
        assertNotNull(result.invoice().journalId());
        assertEquals(1, result.invoice().lines().size());
        assertEquals(result.taxRuleId(), result.invoice().lines().getFirst().taxRuleId());
        assertTrue(result.invoice().lines().getFirst().description().contains(preview.contractReference()));
        assertEquals(invoicesBefore + 1, invoiceCount());
        assertEquals(journalsBefore + 1, journalCount());

        assertEquals(result, workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory));
        assertEquals(result, workflow.subscriptionBillingResult(ADMIN, ENTITY_ID, preview.id()));
        assertEquals(invoicesBefore + 1, invoiceCount());
        assertEquals(journalsBefore + 1, journalCount());
        assertEquals("PREVIEW", subscriptions.resolveBillingSource(ADMIN, ENTITY_ID, preview.id())
                .preview().status());
    }

    /** A retry with another country or category conflicts instead of creating a second tax decision. */
    @Test
    void rejectsChangedTaxInputsOnRetry() {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory);
        int invoicesBefore = invoiceCount();

        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "DE", taxCategory));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory + "X"));
        assertEquals(invoicesBefore, invoiceCount());
    }

    /** A zero preview records a durable no-charge result with no invoice, tax or journal. */
    @Test
    void zeroPreviewRecordsNoChargeWithoutInvoiceOrJournal() {
        SubscriptionBillingPreview preview = preview("0.00", LocalDate.of(2030, 5, 1));
        int invoicesBefore = invoiceCount();
        int journalsBefore = journalCount();

        SubscriptionBillingResult result = workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), null, null);

        assertFalse(result.invoiced());
        assertEquals(SubscriptionBillingResult.Outcome.NO_CHARGE, result.outcome());
        assertEquals(null, result.invoice());
        assertEquals(result, workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory));
        assertEquals(result, workflow.subscriptionBillingResult(ADMIN, ENTITY_ID, preview.id()));
        assertEquals(invoicesBefore, invoiceCount());
        assertEquals(journalsBefore, journalCount());
        assertEquals(1, resultRows(preview.id()));
    }

    /** Missing, malformed, unknown and inclusive tax inputs leave no invoice and no Workflow result. */
    @Test
    void rejectsMissingOrIneligibleTaxInputsWithoutWrites() {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        String inclusive = "SBINC" + suffix;
        pricing.createTaxCategory(ADMIN, ENTITY_ID, inclusive, "Inclusive subscription tax " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, inclusive, new BigDecimal("20.00"), true,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        int invoicesBefore = invoiceCount();

        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), null, taxCategory));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NLD", taxCategory));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", " "));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", "SBMISSING" + suffix));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", inclusive));
        assertEquals(invoicesBefore, invoiceCount());
        assertEquals(0, resultRows(preview.id()));
    }

    /** A closed invoice-date period rolls back the draft invoice and the Workflow result. */
    @Test
    void closedFiscalPeriodRollsBackInvoiceAndResult() {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2029, 3, 1));
        assertEquals(LocalDate.of(2029, 4, 1), preview.dueOn());
        ensurePeriod("SB-FY29", LocalDate.of(2029, 1, 1), LocalDate.of(2029, 12, 31), true);
        int invoicesBefore = invoiceCount();
        int journalsBefore = journalCount();

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory));

        assertTrue(failure.getMessage().toLowerCase().contains("period"));
        assertEquals(invoicesBefore, invoiceCount());
        assertEquals(journalsBefore, journalCount());
        assertEquals(0, resultRows(preview.id()));
    }

    /** An unavailable AR mapping rolls everything back; the exact retry succeeds after repair. */
    @Test
    void rollsBackWhenAccountingPostFailsThenRetries() {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        long receivableAccountId = accounting.requireMappedAccount(
                ADMIN, ENTITY_ID, AccountRole.ACCOUNTS_RECEIVABLE).id();
        int invoicesBefore = invoiceCount();
        int journalsBefore = journalCount();
        accounting.clearAccountMapping(ADMIN, ENTITY_ID, AccountRole.ACCOUNTS_RECEIVABLE);
        try {
            assertThrows(IllegalArgumentException.class,
                    () -> workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory));
        } finally {
            accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.ACCOUNTS_RECEIVABLE, receivableAccountId);
        }
        assertEquals(invoicesBefore, invoiceCount());
        assertEquals(journalsBefore, journalCount());
        assertEquals(0, resultRows(preview.id()));

        assertTrue(workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory).invoiced());
        assertEquals(invoicesBefore + 1, invoiceCount());
    }

    /** Concurrent exact requests converge on one posted invoice and one stored result. */
    @Test
    void concurrentExactRequestsCreateOneInvoice() throws Exception {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        int invoicesBefore = invoiceCount();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<SubscriptionBillingResult> first = CompletableFuture.supplyAsync(
                    () -> billAtGate(ready, start, preview), executor);
            CompletableFuture<SubscriptionBillingResult> second = CompletableFuture.supplyAsync(
                    () -> billAtGate(ready, start, preview), executor);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertEquals(invoicesBefore + 1, invoiceCount());
            assertEquals(1, resultRows(preview.id()));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** A committed result and invoice survive reopening the same file-H2 database. */
    @Test
    void resultSurvivesFileDatabaseReload() {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        SubscriptionBillingResult result = workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory);

        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                SubscriptionBillingWorkflowTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl(), "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off").run()) {
            assertEquals(result, reloaded.getBean(SubscriptionBillingWorkflowService.class)
                    .subscriptionBillingResult(ADMIN, ENTITY_ID, preview.id()));
        }
    }

    /** Denies viewers, unknown previews and invalid identifiers before any write. */
    @Test
    void deniesViewerAndInvalidSources() {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        platform.setViewerEntityAccess(ADMIN, ENTITY_ID, true);
        int invoicesBefore = invoiceCount();

        assertThrows(SecurityException.class,
                () -> workflow.billPreview(VIEWER, ENTITY_ID, preview.id(), "NL", taxCategory));
        assertThrows(SecurityException.class,
                () -> workflow.subscriptionBillingResult(VIEWER, ENTITY_ID, preview.id()));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, 9_999_999L, "NL", taxCategory));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.billPreview(ADMIN, ENTITY_ID, 0, "NL", taxCategory));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.subscriptionBillingResult(ADMIN, ENTITY_ID, preview.id()));
        assertEquals(invoicesBefore, invoiceCount());
        assertEquals(0, resultRows(preview.id()));
    }

    private SubscriptionBillingResult billAtGate(CountDownLatch ready, CountDownLatch start,
                                                 SubscriptionBillingPreview preview) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release concurrent billing requests.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to bill a preview.", exception);
        }
        return workflow.billPreview(ADMIN, ENTITY_ID, preview.id(), "NL", taxCategory);
    }

    /** Creates a contract starting on {@code startsOn} and returns its earliest persisted renewal preview. */
    private SubscriptionBillingPreview preview(String monthlyFee, LocalDate startsOn) {
        long planId = subscriptions.createPlan(ADMIN, ENTITY_ID, "SBPLAN-" + suffix, "Plan " + suffix,
                new BigDecimal(monthlyFee), currency, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        String reference = "SBSUB-" + suffix;
        subscriptions.createContract(ADMIN, ENTITY_ID, reference, customerId, planId, startsOn);
        subscriptions.previewRenewals(ADMIN, ENTITY_ID, LocalDate.of(2030, 6, 15));
        return subscriptions.searchBillingPreviews(ADMIN, ENTITY_ID, reference, 0, 100).entries().stream()
                .min(Comparator.comparing(SubscriptionBillingPreview::periodStart)).orElseThrow();
    }

    private void ensurePeriod(String name, LocalDate from, LocalDate to, boolean close) {
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals(name))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, name, from, to);
        }
        if (close) {
            long periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                    .filter(period -> period.name().equals(name)).findFirst().orElseThrow().id();
            platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);
        }
    }

    private int invoiceCount() {
        return receivables.searchInvoices(ADMIN, ENTITY_ID, "SUB-", null, 0, 100).entries().size();
    }

    private int journalCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                + "AND status = 'POSTED'", Integer.class, ENTITY_ID);
    }

    private int resultRows(long previewId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workflow_subscription_billing "
                + "WHERE entity_id = ? AND preview_id = ?", Integer.class, ENTITY_ID, previewId);
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("subscription-billing-workflow").toAbsolutePath()
                .normalize() + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }
}
