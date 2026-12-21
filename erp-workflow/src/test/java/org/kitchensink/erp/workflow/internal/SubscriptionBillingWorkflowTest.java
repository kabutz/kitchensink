// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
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
import org.kitchensink.erp.foundation.api.Page;
import org.kitchensink.erp.foundation.api.PageRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingBatchItemRequest;
import org.kitchensink.erp.workflow.api.SubscriptionBillingBatchPreview;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJob;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJobService;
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

/** Verifies atomic single and batched Subscription billing, durable outcomes, recovery and rollback. */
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
    @Autowired private SubscriptionBillingJobService billingJobs;
    @Autowired private SubscriptionBillingWorkflowService workflow;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long customerId;
    private String currency;
    private String taxCategory;
    private int previewNumber;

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
        previewNumber = 0;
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

    /** The bounded report read filters by inclusive dates and recorded cutoff and pages immutable outcomes. */
    @Test
    void searchesBillingOutcomesByDateAndRecordedCutoffWithoutRunningJobs() {
        LocalDate startsOn = LocalDate.of(2030, 5, 1).plusDays(Integer.parseInt(suffix));
        SubscriptionBillingPreview invoicedPreview = preview("36.00", startsOn);
        SubscriptionBillingPreview noChargePreview = preview("0.00", startsOn.plusDays(1));
        SubscriptionBillingResult invoiced = workflow.billPreview(ADMIN, ENTITY_ID, invoicedPreview.id(), "NL", taxCategory);
        SubscriptionBillingResult noCharge = workflow.billPreview(ADMIN, ENTITY_ID, noChargePreview.id(), null, null);
        int jobsBeforeSearch = jobCount();
        LocalDate from = invoicedPreview.dueOn().isBefore(noChargePreview.dueOn())
                ? invoicedPreview.dueOn() : noChargePreview.dueOn();
        LocalDate through = invoicedPreview.dueOn().isAfter(noChargePreview.dueOn())
                ? invoicedPreview.dueOn() : noChargePreview.dueOn();

        Page<SubscriptionBillingResult> beforeCutoff = workflow.searchSubscriptionBillingResults(ADMIN, ENTITY_ID,
                from, through, invoiced.recordedAt().minusNanos(1), new PageRequest(0, 10));
        assertTrue(beforeCutoff.items().isEmpty());

        Page<SubscriptionBillingResult> firstPage = workflow.searchSubscriptionBillingResults(ADMIN, ENTITY_ID,
                from, through, invoiced.recordedAt(), new PageRequest(0, 1));
        Page<SubscriptionBillingResult> secondPage = workflow.searchSubscriptionBillingResults(ADMIN, ENTITY_ID,
                from, through, invoiced.recordedAt(), new PageRequest(1, 1));
        assertEquals(1, firstPage.items().size());
        assertTrue(firstPage.hasNext());
        assertEquals(1, secondPage.items().size());
        assertFalse(secondPage.hasNext());
        List<SubscriptionBillingResult> ordered = List.of(invoiced, noCharge).stream()
                .sorted(Comparator.comparing((SubscriptionBillingResult result) -> result.source().preview().dueOn())
                        .thenComparingLong(result -> result.source().preview().id()))
                .toList();
        assertEquals(ordered.get(0), firstPage.items().getFirst());
        assertEquals(ordered.get(1), secondPage.items().getFirst());
        assertNotNull(invoiced.invoice());
        assertEquals(SubscriptionBillingResult.Outcome.NO_CHARGE, noCharge.outcome());
        assertNull(noCharge.invoice());
        assertEquals(invoiced.recordedAt(), workflow.subscriptionBillingResult(ADMIN, ENTITY_ID,
                invoicedPreview.id()).recordedAt());

        Page<SubscriptionBillingResult> outsideDateRange = workflow.searchSubscriptionBillingResults(ADMIN,
                ENTITY_ID, through.plusDays(1), through.plusDays(2), invoiced.recordedAt(), new PageRequest(0, 10));
        assertTrue(outsideDateRange.items().isEmpty());
        long otherEntity = createEntity("SBO" + suffix);
        Page<SubscriptionBillingResult> otherEntityResults = workflow.searchSubscriptionBillingResults(ADMIN,
                otherEntity, from, through, invoiced.recordedAt(), new PageRequest(0, 10));
        assertTrue(otherEntityResults.items().isEmpty());
        assertEquals(jobsBeforeSearch, jobCount());
    }

    /** The result query remains administrator-only and requires complete, ordered date and as-of bounds. */
    @Test
    void billingOutcomeSearchRejectsUnauthorizedAndInvalidBounds() {
        LocalDate date = LocalDate.of(2030, 5, 1);
        Instant recordedAt = Instant.parse("2030-06-15T10:00:00Z");

        assertThrows(SecurityException.class, () -> workflow.searchSubscriptionBillingResults(VIEWER, ENTITY_ID,
                date, date, recordedAt, new PageRequest(0, 10)));
        assertThrows(IllegalArgumentException.class, () -> workflow.searchSubscriptionBillingResults(ADMIN, 0,
                date, date, recordedAt, new PageRequest(0, 10)));
        assertThrows(IllegalArgumentException.class, () -> workflow.searchSubscriptionBillingResults(ADMIN,
                ENTITY_ID, date.plusDays(1), date, recordedAt, new PageRequest(0, 10)));
        assertThrows(IllegalArgumentException.class, () -> workflow.searchSubscriptionBillingResults(ADMIN,
                ENTITY_ID, null, date, recordedAt, new PageRequest(0, 10)));
    }

    /** Batch preview reports per-item readiness without creating job, invoice, journal or result rows. */
    @Test
    void batchPreviewIsReadOnlyAndReportsPerItemTaxReadiness() {
        SubscriptionBillingPreview ready = preview("36.00", LocalDate.of(2030, 5, 1));
        SubscriptionBillingPreview taxRequired = preview("24.00", LocalDate.of(2030, 5, 1));
        SubscriptionBillingPreview noCharge = preview("0.00", LocalDate.of(2030, 5, 1));
        String missingCategory = "SBMISSING" + suffix;
        List<SubscriptionBillingBatchItemRequest> requests = List.of(
                new SubscriptionBillingBatchItemRequest(taxRequired.id(), "NL", missingCategory),
                new SubscriptionBillingBatchItemRequest(noCharge.id(), null, null),
                new SubscriptionBillingBatchItemRequest(ready.id(), "nl", taxCategory));
        int invoicesBefore = invoiceCount();
        int journalsBefore = journalCount();
        int jobsBefore = jobCount();
        int auditEventsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);

        assertThrows(IllegalArgumentException.class, () -> billingJobs.previewBatch(ADMIN, ENTITY_ID, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> billingJobs.previewBatch(ADMIN, ENTITY_ID, List.of(requests.getFirst(), requests.getFirst())));
        SubscriptionBillingBatchPreview batch = billingJobs.previewBatch(ADMIN, ENTITY_ID, requests);

        assertEquals(3, batch.items().size());
        var readyItem = batchItem(batch, ready.id());
        var taxItem = batchItem(batch, taxRequired.id());
        var noChargeItem = batchItem(batch, noCharge.id());
        assertEquals(SubscriptionBillingBatchPreview.Readiness.READY, readyItem.readiness());
        assertEquals("NL", readyItem.countryCode());
        assertEquals(taxCategory, readyItem.taxCategoryCode());
        assertEquals(SubscriptionBillingBatchPreview.Readiness.TAX_RULE_REQUIRED, taxItem.readiness());
        assertTrue(taxItem.detail().contains("Tax category not found in this entity."), taxItem.detail());
        assertEquals(SubscriptionBillingBatchPreview.Readiness.NO_CHARGE, noChargeItem.readiness());
        assertNull(noChargeItem.countryCode());
        assertNull(noChargeItem.taxCategoryCode());
        assertEquals(invoicesBefore, invoiceCount());
        assertEquals(journalsBefore, journalCount());
        assertEquals(jobsBefore, jobCount());
        assertEquals(auditEventsBefore, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertEquals(0, resultRows(ready.id()));
        assertEquals(0, resultRows(taxRequired.id()));
        assertEquals(0, resultRows(noCharge.id()));
    }

    /** A mixed job retains successes, records a tax failure and recovers it after file-H2 reload. */
    @Test
    void mixedBatchIsDurableRecoverableAndIdempotent() {
        SubscriptionBillingPreview ready = preview("36.00", LocalDate.of(2030, 5, 1));
        SubscriptionBillingPreview taxRequired = preview("24.00", LocalDate.of(2030, 5, 1));
        SubscriptionBillingPreview noCharge = preview("0.00", LocalDate.of(2030, 5, 1));
        String missingCategory = "SBMISSING" + suffix;
        List<SubscriptionBillingBatchItemRequest> requests = List.of(
                new SubscriptionBillingBatchItemRequest(ready.id(), "NL", taxCategory),
                new SubscriptionBillingBatchItemRequest(taxRequired.id(), "NL", missingCategory),
                new SubscriptionBillingBatchItemRequest(noCharge.id(), null, null));
        String requestKey = "SB-BATCH-" + suffix;
        int invoicesBefore = invoiceCount();
        int journalsBefore = journalCount();
        int auditEventsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);

        SubscriptionBillingJob partial = billingJobs.executeBatch(ADMIN, ENTITY_ID, requestKey, requests);

        assertEquals(SubscriptionBillingJob.State.PARTIAL, partial.state());
        assertEquals(3, partial.totalItems());
        var invoicedItem = jobItem(partial, ready.id());
        var failedItem = jobItem(partial, taxRequired.id());
        var noChargeItem = jobItem(partial, noCharge.id());
        assertEquals(SubscriptionBillingJob.ItemState.INVOICED, invoicedItem.state());
        assertEquals(SubscriptionBillingJob.ItemState.FAILED, failedItem.state());
        assertEquals(1, invoicedItem.attempts());
        assertEquals(1, failedItem.attempts());
        assertEquals("NL", failedItem.countryCode());
        assertEquals(missingCategory, failedItem.taxCategoryCode());
        assertTrue(failedItem.failureMessage().contains("Tax category not found in this entity."),
                failedItem.failureMessage());
        assertEquals(SubscriptionBillingJob.ItemState.NO_CHARGE, noChargeItem.state());
        assertEquals(1, noChargeItem.attempts());
        assertNull(noChargeItem.invoiceId());
        assertEquals(invoicesBefore + 1, invoiceCount());
        assertEquals(journalsBefore + 1, journalCount());
        assertEquals(1, resultRows(ready.id()));
        assertEquals(0, resultRows(taxRequired.id()));
        assertEquals(1, resultRows(noCharge.id()));
        assertEquals(1, historyEventCount(partial, SubscriptionBillingJob.EventType.JOB_CREATED));
        assertEquals(1, historyEventCount(partial, SubscriptionBillingJob.EventType.ITEM_FAILED));
        assertEquals(Instant.parse("2030-06-15T10:00:00Z"), partial.history().getFirst().occurredAt());
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit WHERE description LIKE ?",
                Integer.class, "Subscription billing job " + partial.id() + " created%") > 0);
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class) > auditEventsBefore);

        SubscriptionBillingJob duplicate = billingJobs.executeBatch(ADMIN, ENTITY_ID, requestKey, requests);
        assertEquals(partial.id(), duplicate.id());
        assertThrows(IllegalArgumentException.class, () -> billingJobs.executeBatch(ADMIN, ENTITY_ID, requestKey,
                List.of(new SubscriptionBillingBatchItemRequest(ready.id(), "DE", taxCategory), requests.get(1),
                        requests.get(2))));
        assertEquals(invoicesBefore + 1, invoiceCount());
        assertEquals(journalsBefore + 1, journalCount());

        try (ConfigurableApplicationContext reloaded = reloadApplication()) {
            PricingService reloadedPricing = reloaded.getBean(PricingService.class);
            reloadedPricing.createTaxCategory(ADMIN, ENTITY_ID, missingCategory, "Recovered subscription tax " + suffix);
            reloadedPricing.createTaxRule(ADMIN, ENTITY_ID, missingCategory, new BigDecimal("20.00"), false,
                    LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
            SubscriptionBillingJobService reloadedJobs = reloaded.getBean(SubscriptionBillingJobService.class);
            SubscriptionBillingJob persisted = reloadedJobs.billingJob(ADMIN, ENTITY_ID, partial.id());
            assertEquals(SubscriptionBillingJob.State.PARTIAL, persisted.state());
            assertEquals(invoicedItem.invoiceId(), jobItem(persisted, ready.id()).invoiceId());
            assertEquals(1, historyEventCount(persisted, SubscriptionBillingJob.EventType.ITEM_FAILED));

            SubscriptionBillingJob completed = reloadedJobs.recoverBillingJob(ADMIN, ENTITY_ID, partial.id());

            assertEquals(SubscriptionBillingJob.State.COMPLETED, completed.state());
            assertEquals(2, completed.invoicedItems());
            assertEquals(1, completed.noChargeItems());
            assertEquals(0, completed.failedItems());
            assertEquals(SubscriptionBillingJob.ItemState.INVOICED, jobItem(completed, taxRequired.id()).state());
            assertEquals(1, jobItem(completed, ready.id()).attempts());
            assertEquals(1, jobItem(completed, noCharge.id()).attempts());
            assertEquals(2, jobItem(completed, taxRequired.id()).attempts());
            assertEquals(1, historyEventCount(completed, SubscriptionBillingJob.EventType.JOB_CREATED));
            assertEquals(1, historyEventCount(completed, SubscriptionBillingJob.EventType.JOB_RECOVERY_STARTED));
            assertEquals(1, historyEventCount(completed, SubscriptionBillingJob.EventType.ITEM_RECOVERY_STARTED));
            assertEquals(invoicesBefore + 2, reloaded.getBean(ReceivablesService.class)
                    .searchInvoices(ADMIN, ENTITY_ID, "SUB-", null, 0, 100).entries().size());
            assertEquals(journalsBefore + 2, reloaded.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? AND status = 'POSTED'",
                    Integer.class, ENTITY_ID));

            assertEquals(completed, reloadedJobs.recoverBillingJob(ADMIN, ENTITY_ID, partial.id()));
            assertEquals(invoicesBefore + 2, reloaded.getBean(ReceivablesService.class)
                    .searchInvoices(ADMIN, ENTITY_ID, "SUB-", null, 0, 100).entries().size());
        }
    }

    /** Concurrent exact batch submissions create one durable job and one invoice. */
    @Test
    void concurrentExactBatchRequestsCreateOneJobAndInvoice() throws Exception {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        List<SubscriptionBillingBatchItemRequest> requests = List.of(
                new SubscriptionBillingBatchItemRequest(preview.id(), "NL", taxCategory));
        String requestKey = "SB-CONCURRENT-" + suffix;
        int invoicesBefore = invoiceCount();
        int journalsBefore = journalCount();
        int jobsBefore = jobCount();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<SubscriptionBillingJob> first = CompletableFuture.supplyAsync(
                    () -> executeBatchAtGate(ready, start, requestKey, requests), executor);
            CompletableFuture<SubscriptionBillingJob> second = CompletableFuture.supplyAsync(
                    () -> executeBatchAtGate(ready, start, requestKey, requests), executor);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            long firstId = first.get(30, TimeUnit.SECONDS).id();
            long secondId = second.get(30, TimeUnit.SECONDS).id();
            assertEquals(firstId, secondId);
            assertEquals(SubscriptionBillingJob.State.COMPLETED,
                    billingJobs.billingJob(ADMIN, ENTITY_ID, firstId).state());
            assertEquals(invoicesBefore + 1, invoiceCount());
            assertEquals(journalsBefore + 1, journalCount());
            assertEquals(jobsBefore + 1, jobCount());
            assertEquals(1, resultRows(preview.id()));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** Batch preview, execution, inspection and recovery remain administrator-only and entity-scoped. */
    @Test
    void batchCommandsDenyViewersAndForeignEntities() {
        SubscriptionBillingPreview preview = preview("36.00", LocalDate.of(2030, 5, 1));
        List<SubscriptionBillingBatchItemRequest> requests = List.of(
                new SubscriptionBillingBatchItemRequest(preview.id(), "NL", taxCategory));
        int jobsBefore = jobCount();
        int invoicesBefore = invoiceCount();
        assertThrows(SecurityException.class, () -> billingJobs.previewBatch(VIEWER, ENTITY_ID, requests));
        assertThrows(SecurityException.class,
                () -> billingJobs.executeBatch(VIEWER, ENTITY_ID, "SB-VIEWER-" + suffix, requests));
        SubscriptionBillingJob job = billingJobs.executeBatch(ADMIN, ENTITY_ID, "SB-ISOLATE-" + suffix, requests);
        assertThrows(SecurityException.class, () -> billingJobs.billingJob(VIEWER, ENTITY_ID, job.id()));
        assertThrows(SecurityException.class, () -> billingJobs.recoverBillingJob(VIEWER, ENTITY_ID, job.id()));

        long foreignEntity = createEntity("SBFOR" + suffix);
        assertThrows(IllegalArgumentException.class,
                () -> billingJobs.previewBatch(ADMIN, foreignEntity, requests));
        assertThrows(IllegalArgumentException.class,
                () -> billingJobs.billingJob(ADMIN, foreignEntity, job.id()));
        assertThrows(IllegalArgumentException.class,
                () -> billingJobs.recoverBillingJob(ADMIN, foreignEntity, job.id()));
        assertEquals(jobsBefore + 1, jobCount());
        assertEquals(invoicesBefore + 1, invoiceCount());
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

    private SubscriptionBillingBatchPreview.Item batchItem(SubscriptionBillingBatchPreview preview, long previewId) {
        return preview.items().stream().filter(item -> item.source().preview().id() == previewId)
                .findFirst().orElseThrow();
    }

    private SubscriptionBillingJob.Item jobItem(SubscriptionBillingJob job, long previewId) {
        return job.items().stream().filter(item -> item.previewId() == previewId).findFirst().orElseThrow();
    }

    private long historyEventCount(SubscriptionBillingJob job, SubscriptionBillingJob.EventType eventType) {
        return job.history().stream().filter(entry -> entry.eventType() == eventType).count();
    }

    private int jobCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workflow_subscription_billing_job WHERE entity_id = ?",
                Integer.class, ENTITY_ID);
    }

    private long createEntity(String code) {
        platform.createLegalEntity(ADMIN, code, "Foreign subscription entity " + suffix, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    private SubscriptionBillingJob executeBatchAtGate(CountDownLatch ready, CountDownLatch start,
                                                      String requestKey,
                                                      List<SubscriptionBillingBatchItemRequest> requests) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release concurrent billing batches.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to execute a billing batch.", exception);
        }
        return billingJobs.executeBatch(ADMIN, ENTITY_ID, requestKey, requests);
    }

    private ConfigurableApplicationContext reloadApplication() {
        return new SpringApplicationBuilder(SubscriptionBillingWorkflowTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl(), "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off").run();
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
        String previewSuffix = suffix + "-" + ++previewNumber;
        long planId = subscriptions.createPlan(ADMIN, ENTITY_ID, "SBPLAN-" + previewSuffix, "Plan " + previewSuffix,
                new BigDecimal(monthlyFee), currency, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        String reference = "SBSUB-" + previewSuffix;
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
