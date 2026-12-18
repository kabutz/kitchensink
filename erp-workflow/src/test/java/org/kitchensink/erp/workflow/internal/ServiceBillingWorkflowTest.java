// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.service.api.ServiceBillableInvoiceLink;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.ServiceChargeAuthorization;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationRequest;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationService;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.workflow.api.ServiceBillingResult;
import org.kitchensink.erp.workflow.api.ServiceBillingWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Verifies atomic Service-to-Receivables billing, no-charge outcomes and durable owner links. */
@SpringBootTest(classes = ServiceBillingWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ServiceBillingWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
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
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger RUN = new AtomicInteger();
    private static final AtomicInteger REFERENCE = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private ServiceTicketService tickets;
    @Autowired private ServiceChargeAuthorizationService authorizations;
    @Autowired private ServiceBillableWorkService billableWork;
    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @Autowired private ServiceBillingWorkflowService workflow;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long customerId;
    private long billingAddressId;
    private String taxCategory;
    private long ticketId;

    /** Registers an isolated file-H2 database and every owner-module migration location. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", ServiceBillingWorkflowTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates the approved customer, billing address, installed asset, and open accounting period. */
    @BeforeEach
    void setUpServiceBillingFixture() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("WF-FY30"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "WF-FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        String customerReference = reference("WFCUST");
        customerId = crm.createAccount(ADMIN, ENTITY_ID, customerReference, "Workflow billing customer " + suffix,
                AccountType.ORGANIZATION, null, customerReference + "-ID", null);
        crm.setCreditStatus(ADMIN, ENTITY_ID, customerId, org.kitchensink.erp.crm.api.CreditStatus.APPROVED);
        billingAddressId = crm.createAddress(ADMIN, ENTITY_ID, customerId, AddressType.BILLING,
                "10 Workflow Road", "Suite 2", "Rotterdam", "South Holland", "3011AA", "NL");

        String family = reference("WFFAM");
        String category = reference("WFCAT");
        catalog.createFamily(ADMIN, ENTITY_ID, family, "Workflow service family " + suffix);
        catalog.createCategory(ADMIN, ENTITY_ID, category, "Workflow service category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long equipmentSkuId = catalog.createProduct(ADMIN, ENTITY_ID, reference("WF-EQUIP"),
                "Workflow service equipment " + suffix, family, category, "EA", TrackingPolicy.SERIAL,
                null, null, null, null, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, equipmentSkuId, CatalogLifecycle.ACTIVE);
        createInstalledAsset(equipmentSkuId);
        ticketId = tickets.openTicket(ADMIN, ENTITY_ID, new ServiceTicketOpenRequest(reference("WFTICKET"),
                70_000L + RUN.get(), "MECHANICAL_FAILURE", "Workflow service billing ticket",
                new ServiceSlaPolicy(java.time.Duration.ofHours(8)), businessCalendar(),
                reference("WFSLA"))).id();

        taxCategory = reference("WFTAX");
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Workflow service tax " + suffix);
    }

    /** Chargeable labor becomes one SERVICE invoice, preserves the rule and line mapping, and retries exactly. */
    @Test
    void postsOneInvoiceForMixedWorkAndReturnsThePersistedLinkOnRetry() {
        Fixture fixture = completeWork(true, true, true);

        ServiceBillingResult result = bill(fixture);

        assertEquals(ServiceBillableWork.Outcome.MIXED, result.work().outcome());
        assertTrue(result.invoiced());
        assertEquals(ReceivableInvoiceStatus.POSTED, result.invoice().status());
        assertEquals(ReceivableInvoiceSourceType.SERVICE, result.invoice().sourceType());
        assertEquals("SERVICE:" + result.work().id(), result.invoice().sourceKey());
        assertEquals(customerId, result.invoice().accountId());
        assertEquals(DATE, result.invoice().invoiceDate());
        assertEquals("EUR", result.invoice().currency());
        assertEquals(new BigDecimal("250.00"), result.invoice().netAmount());
        assertEquals(new BigDecimal("50.00"), result.invoice().taxAmount());
        assertEquals(new BigDecimal("300.00"), result.invoice().grossAmount());
        assertEquals(1, result.invoice().lines().size());
        var invoiceLine = result.invoice().lines().getFirst();
        assertEquals(1, invoiceLine.lineNumber());
        assertEquals(fixture.taxRule().id(), invoiceLine.taxRuleId());
        assertEquals(new BigDecimal("2.500000"), invoiceLine.quantity());
        assertEquals(new BigDecimal("100.000000"), invoiceLine.unitPrice());
        assertEquals(new BigDecimal("250.00"), invoiceLine.netAmount());
        assertEquals(new BigDecimal("50.00"), invoiceLine.taxAmount());
        assertEquals(new BigDecimal("300.00"), invoiceLine.grossAmount());
        assertEquals(ServiceBillableInvoiceLink.Outcome.INVOICED, result.link().outcome());
        assertEquals(1, result.link().lines().size());
        assertEquals(1, result.link().lines().getFirst().serviceLineNumber());
        assertEquals(1, result.link().lines().getFirst().receivableInvoiceLineNumber());
        assertEquals(fixture.taxRule().id(), result.link().lines().getFirst().taxRuleId());
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceBillingResult(result.work(), result.link(), null));
        ServiceBillableInvoiceLink wrongCurrencyLink = new ServiceBillableInvoiceLink(
                result.link().entityId(), result.link().billableWorkId(), result.link().sourceKey(),
                result.link().outcome(), result.link().invoiceId(), "GBP", result.link().invoiceDate(),
                result.link().linkedAt(), result.link().linkedBy(), result.link().lines());
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceBillingResult(result.work(), wrongCurrencyLink, result.invoice()));
        ServiceBillableInvoiceLink wrongMappingLink = new ServiceBillableInvoiceLink(
                result.link().entityId(), result.link().billableWorkId(), result.link().sourceKey(),
                result.link().outcome(), result.link().invoiceId(), result.link().currency(),
                result.link().invoiceDate(), result.link().linkedAt(), result.link().linkedBy(),
                List.of(new ServiceBillableInvoiceLink.Line(999, 1, fixture.taxRule().id())));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceBillingResult(result.work(), wrongMappingLink, result.invoice()));
        assertEquals(result, bill(fixture));
        assertEquals(result, workflow.serviceBillingResult(ADMIN, ENTITY_ID, result.work().id()));
        assertEquals(result.link(), billableWork.invoiceLink(ADMIN, ENTITY_ID, result.work().id()).orElseThrow());
        assertEquals(1, receivables.searchInvoices(ADMIN, ENTITY_ID, "SV-" + result.work().id(),
                ReceivableInvoiceStatus.POSTED, 0, 10).entries().size());

        var journal = accounting.journal(ADMIN, ENTITY_ID, result.invoice().journalId());
        BigDecimal debits = journal.lines().stream().map(line -> line.debit())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(line -> line.credit())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debits.compareTo(new BigDecimal("300.00")));
        assertEquals(0, credits.compareTo(new BigDecimal("300.00")));
    }

    /** Completed work with no customer charge persists an explicit no-invoice outcome and is idempotent. */
    @Test
    void recordsNoChargeWithoutCreatingInvoiceOrJournal() {
        Fixture fixture = completeWork(false, true, true);
        int journalCountBefore = postedJournalCount();

        ServiceBillingResult result = bill(fixture);

        assertFalse(result.invoiced());
        assertNull(result.invoice());
        assertEquals(ServiceBillableInvoiceLink.Outcome.NO_CHARGE, result.link().outcome());
        assertNull(result.link().invoiceId());
        assertTrue(result.link().lines().isEmpty());
        assertTrue(receivables.searchInvoices(ADMIN, ENTITY_ID, "SV-" + result.work().id(),
                null, 0, 10).entries().isEmpty());
        assertEquals(journalCountBefore, postedJournalCount());
        assertEquals(result, bill(fixture));
        assertEquals(result, workflow.serviceBillingResult(ADMIN, ENTITY_ID, result.work().id()));
    }

    /** An unavailable AR mapping rolls back the draft and Service link; retry succeeds after repair. */
    @Test
    void rollsBackInvoiceAndLinkWhenAccountingPostFailsThenRetries() {
        Fixture fixture = completeWork(true, false, true);
        long receivableAccountId = accounting.requireMappedAccount(
                ADMIN, ENTITY_ID, AccountRole.ACCOUNTS_RECEIVABLE).id();
        int journalCountBefore = postedJournalCount();
        int invoiceCountBefore = serviceInvoiceCount();
        accounting.clearAccountMapping(ADMIN, ENTITY_ID, AccountRole.ACCOUNTS_RECEIVABLE);

        try {
            assertThrows(IllegalArgumentException.class, () -> bill(fixture));
        } finally {
            accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.ACCOUNTS_RECEIVABLE, receivableAccountId);
        }

        assertEquals(ServiceTicketState.IN_PROGRESS,
                tickets.ticket(ADMIN, ENTITY_ID, fixture.ticketId()).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
        assertEquals(journalCountBefore, postedJournalCount());

        ServiceBillingResult retry = bill(fixture);
        assertTrue(retry.invoiced());
        assertEquals(invoiceCountBefore + 1, serviceInvoiceCount());
    }

    /** A closed invoice-date fiscal period prevents both draft posting and the Service billing link. */
    @Test
    void closedFiscalPeriodRollsBackInvoiceAndServiceLink() {
        LocalDate invoiceDate = LocalDate.of(2031, 6, 15);
        Fixture fixture = completeWork(true, false, true,
                ServiceChargeAuthorizationRequest.PriceBasis.NET, new BigDecimal("2.50"), invoiceDate);
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .noneMatch(period -> period.name().equals("WF-CLOSED-FY31"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "WF-CLOSED-FY31",
                    LocalDate.of(2031, 1, 1), LocalDate.of(2031, 12, 31));
        }
        long periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .filter(period -> period.name().equals("WF-CLOSED-FY31")).findFirst().orElseThrow().id();
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);
        int journalCountBefore = postedJournalCount();
        int invoiceCountBefore = serviceInvoiceCount();

        IllegalArgumentException periodFailure = assertThrows(IllegalArgumentException.class, () -> bill(fixture));
        assertTrue(periodFailure.getMessage().toLowerCase().contains("period"));

        assertEquals(ServiceTicketState.IN_PROGRESS,
                tickets.ticket(ADMIN, ENTITY_ID, fixture.ticketId()).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
        assertEquals(journalCountBefore, postedJournalCount());
    }

    /** Missing invoice-date tax rules fail before invoice creation or Service source linking. */
    @Test
    void rejectsMissingInvoiceDateTaxRule() {
        Fixture fixture = completeWork(true, false, false);
        int invoiceCountBefore = serviceInvoiceCount();

        assertThrows(IllegalArgumentException.class, () -> bill(fixture));

        assertEquals(ServiceTicketState.IN_PROGRESS,
                tickets.ticket(ADMIN, ENTITY_ID, fixture.ticketId()).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
    }

    /** Enforces administrator access, positive identifiers, and a persisted result for result reads. */
    @Test
    void rejectsInvalidWorkflowIdentifiersAndMissingBillingResult() {
        assertThrows(SecurityException.class,
                () -> workflow.completeAndBillServiceWork(null, ENTITY_ID, 1, "", null));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.completeAndBillServiceWork(ADMIN, ENTITY_ID, 0, "", null));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.completeAndBillServiceWork(ADMIN, 0, 1, "", null));
        Fixture fixture = completeWork(true, false, true);
        assertThrows(IllegalArgumentException.class,
                () -> workflow.completeAndBillServiceWork(ADMIN, ENTITY_ID, fixture.ticketId(),
                        "different-key", fixture.request()));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.serviceBillingResult(ADMIN, ENTITY_ID, Long.MAX_VALUE));
        assertThrows(SecurityException.class,
                () -> workflow.serviceBillingResult(VIEWER, ENTITY_ID, Long.MAX_VALUE));
    }

    /** Rejects a Pricing rule whose inclusive treatment conflicts with the Service authorization basis. */
    @Test
    void rejectsTaxRuleThatDoesNotMatchAuthorizedPriceBasis() {
        Fixture fixture = completeWork(true, false, true,
                ServiceChargeAuthorizationRequest.PriceBasis.GROSS, new BigDecimal("2.50"));
        int invoiceCountBefore = serviceInvoiceCount();

        assertThrows(IllegalArgumentException.class, () -> bill(fixture));
        assertEquals(ServiceTicketState.IN_PROGRESS,
                tickets.ticket(ADMIN, ENTITY_ID, fixture.ticketId()).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
    }

    /** Refuses Service quantities that Receivables cannot store exactly at its six-decimal precision. */
    @Test
    void rejectsUnrepresentableServiceQuantityBeforeCreatingInvoice() {
        Fixture fixture = completeWork(true, false, true,
                ServiceChargeAuthorizationRequest.PriceBasis.NET, new BigDecimal("2.5000001"));
        int invoiceCountBefore = serviceInvoiceCount();

        assertThrows(IllegalArgumentException.class, () -> bill(fixture));
        assertEquals(ServiceTicketState.IN_PROGRESS,
                tickets.ticket(ADMIN, ENTITY_ID, fixture.ticketId()).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
    }

    /** Enforces the Receivables invoice line cap before creating a draft. */
    @Test
    void rejectsMoreThanFortyChargeableServiceLines() {
        Fixture fixture = completeManyChargeableWork(41);
        int invoiceCountBefore = serviceInvoiceCount();

        assertThrows(IllegalArgumentException.class, () -> bill(fixture));
        assertEquals(ServiceTicketState.IN_PROGRESS,
                tickets.ticket(ADMIN, ENTITY_ID, fixture.ticketId()).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
    }

    /** Concurrent exact requests converge on one posted invoice and one immutable Service link. */
    @Test
    void concurrentExactBillingRequestsCreateOneInvoice() throws Exception {
        Fixture fixture = completeWork(true, false, true);
        int invoiceCountBefore = serviceInvoiceCount();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<ServiceBillingResult> first = CompletableFuture.supplyAsync(
                    () -> invoiceAtGate(ready, start, fixture), executor);
            CompletableFuture<ServiceBillingResult> second = CompletableFuture.supplyAsync(
                    () -> invoiceAtGate(ready, start, fixture), executor);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            ServiceBillingResult firstResult = first.get(30, TimeUnit.SECONDS);
            ServiceBillingResult secondResult = second.get(30, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
            assertEquals(invoiceCountBefore + 1, serviceInvoiceCount());
            assertEquals(firstResult.link(), billableWork.invoiceLink(
                    ADMIN, ENTITY_ID, firstResult.work().id()).orElseThrow());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** A committed Service link and Receivables invoice survive reopening the same file-H2 database. */
    @Test
    void invoiceAndServiceLinkSurviveFileDatabaseReload() {
        Fixture fixture = completeWork(true, false, true);
        ServiceBillingResult result = bill(fixture);

        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                ServiceBillingWorkflowTestApplication.class).web(WebApplicationType.NONE)
                .properties(contextProperties(databaseUrl())).run()) {
            ServiceBillingWorkflowService reloadedWorkflow = reloaded.getBean(ServiceBillingWorkflowService.class);
            ServiceBillableWorkService reloadedService = reloaded.getBean(ServiceBillableWorkService.class);
            ReceivablesService reloadedReceivables = reloaded.getBean(ReceivablesService.class);
            assertEquals(result, reloadedWorkflow.serviceBillingResult(ADMIN, ENTITY_ID, result.work().id()));
            assertEquals(result.link(), reloadedService.invoiceLink(ADMIN, ENTITY_ID,
                    result.work().id()).orElseThrow());
            assertEquals(result.invoice(), reloadedReceivables.invoice(
                    ADMIN, ENTITY_ID, result.invoice().id()));
        }
    }

    /** Denies viewers and cross-entity attempts before writing invoice or Service link data. */
    @Test
    void deniesViewerAndForeignEntityRequests() {
        Fixture fixture = completeWork(true, false, true);
        int invoiceCountBefore = serviceInvoiceCount();
        platform.setViewerEntityAccess(ADMIN, ENTITY_ID, true);
        String otherCode = reference("WF-OTHER");
        platform.createLegalEntity(ADMIN, otherCode, "Other Workflow entity", "GBP");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherCode)).findFirst().orElseThrow().id();

        assertThrows(SecurityException.class, () -> complete(fixture, VIEWER, ENTITY_ID));
        assertThrows(IllegalArgumentException.class, () -> complete(fixture, ADMIN, otherEntityId));
        assertEquals(ServiceTicketState.IN_PROGRESS,
                tickets.ticket(ADMIN, ENTITY_ID, fixture.ticketId()).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
    }

    private Fixture completeWork(boolean chargeable, boolean coveredLine, boolean createTaxRule) {
        return completeWork(chargeable, coveredLine, createTaxRule,
                ServiceChargeAuthorizationRequest.PriceBasis.NET, new BigDecimal("2.50"));
    }

    private Fixture completeWork(boolean chargeable, boolean coveredLine, boolean createTaxRule,
                                 ServiceChargeAuthorizationRequest.PriceBasis priceBasis,
                                 BigDecimal chargeableQuantity) {
        return completeWork(chargeable, coveredLine, createTaxRule, priceBasis, chargeableQuantity, DATE);
    }

    private Fixture completeWork(boolean chargeable, boolean coveredLine, boolean createTaxRule,
                                 ServiceChargeAuthorizationRequest.PriceBasis priceBasis,
                                 BigDecimal chargeableQuantity, LocalDate invoiceDate) {
        List<ServiceChargeAuthorizationRequest.Line> authorizationLines = new ArrayList<>();
        if (chargeable) {
            authorizationLines.add(new ServiceChargeAuthorizationRequest.Line(1,
                    ServiceChargeAuthorizationRequest.LineType.LABOR, "Workflow repair labor", null, "HOUR",
                    new BigDecimal("100.00"), priceBasis,
                    "WORK_AUTHORIZATION", reference("WF-RATE"), "REV-1", invoiceDate, taxCategory,
                    ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE, null));
        }
        if (!chargeable || coveredLine) {
            int lineNumber = chargeable ? 2 : 1;
            authorizationLines.add(new ServiceChargeAuthorizationRequest.Line(lineNumber,
                    ServiceChargeAuthorizationRequest.LineType.LABOR, "Covered Workflow labor", null, "HOUR",
                    BigDecimal.ZERO, null, null, null, null, null, null,
                    ServiceChargeAuthorizationRequest.Disposition.COVERED, reference("WF-COVER")));
        }
        ServiceChargeAuthorizationRequest authorizationRequest = new ServiceChargeAuthorizationRequest(
                stableKey("WF-AUTH-KEY"), chargeable ? "WORK_AUTHORIZATION" : "COVERAGE_DECISION",
                reference("WF-AUTH"), "REV-1", invoiceDate,
                reference("WF-APPROVAL"), billingAddressId, 1, "EUR", authorizationLines);
        ServiceChargeAuthorization authorization = authorizations.authorize(
                ADMIN, ENTITY_ID, ticketId, authorizationRequest);
        tickets.transition(ADMIN, ENTITY_ID, ticketId, new ServiceTicketTransitionRequest(
                stableKey("WF-START"), ServiceTicketCommand.START_WORK, "Begin approved repair"));

        List<ServiceBillableWorkRequest.Line> actualLines = new ArrayList<>();
        if (chargeable) {
            actualLines.add(new ServiceBillableWorkRequest.Line(1, 1, chargeableQuantity, null, null));
        }
        if (!chargeable || coveredLine) {
            int lineNumber = chargeable ? 2 : 1;
            actualLines.add(new ServiceBillableWorkRequest.Line(lineNumber, lineNumber,
                    BigDecimal.ONE, null, null));
        }
        ServiceBillableWorkRequest request = new ServiceBillableWorkRequest(
                stableKey("WF-COMPLETE"), authorization.id(),
                reference("WF-COMPLETION-EVIDENCE"), invoiceDate, actualLines);
        PricingTaxRule taxRule = null;
        if (chargeable && createTaxRule) {
            pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20.00"), false,
                    LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
            taxRule = pricing.taxRule(ADMIN, ENTITY_ID, taxCategory, invoiceDate);
        }
        return new Fixture(ticketId, request, taxRule);
    }

    private Fixture completeManyChargeableWork(int lineCount) {
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20.00"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        List<ServiceChargeAuthorizationRequest.Line> authorizationLines = new ArrayList<>();
        List<ServiceBillableWorkRequest.Line> actualLines = new ArrayList<>();
        for (int lineNumber = 1; lineNumber <= lineCount; lineNumber++) {
            authorizationLines.add(new ServiceChargeAuthorizationRequest.Line(lineNumber,
                    ServiceChargeAuthorizationRequest.LineType.LABOR, "Workflow labor " + lineNumber,
                    null, "HOUR", BigDecimal.ONE, ServiceChargeAuthorizationRequest.PriceBasis.NET,
                    "WORK_AUTHORIZATION", reference("WF-MANY-RATE"), "REV-1", DATE, taxCategory,
                    ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE, null));
            actualLines.add(new ServiceBillableWorkRequest.Line(lineNumber, lineNumber,
                    BigDecimal.ONE, null, null));
        }
        ServiceChargeAuthorization authorization = authorizations.authorize(ADMIN, ENTITY_ID, ticketId,
                new ServiceChargeAuthorizationRequest(stableKey("WF-MANY-AUTH"), "WORK_AUTHORIZATION",
                        reference("WF-MANY-AUTH-SOURCE"), "REV-1", DATE, reference("WF-MANY-APPROVAL"),
                        billingAddressId, 1, "EUR", authorizationLines));
        tickets.transition(ADMIN, ENTITY_ID, ticketId, new ServiceTicketTransitionRequest(
                stableKey("WF-MANY-START"), ServiceTicketCommand.START_WORK, "Begin many-line repair"));
        ServiceBillableWorkRequest request = new ServiceBillableWorkRequest(
                stableKey("WF-MANY-COMPLETE"), authorization.id(),
                reference("WF-MANY-EVIDENCE"), DATE, actualLines);
        return new Fixture(ticketId, request, pricing.taxRule(ADMIN, ENTITY_ID, taxCategory, DATE));
    }

    private void createInstalledAsset(long equipmentSkuId) {
        var account = crm.account(ADMIN, ENTITY_ID, customerId);
        var sku = catalog.sku(ADMIN, ENTITY_ID, equipmentSkuId);
        long assetId = 70_000L + RUN.get();
        String serial = reference("WF-EQUIPMENT");
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive, "
                        + "warranty_evidence_reference, registered_by, registered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, assetId, reference("WF-ASSET"), customerId, account.reference(), account.name(),
                equipmentSkuId, sku.sku(), sku.name(), serial, 100_000L + RUN.get(), reference("WF-SO"),
                200_000L + RUN.get(), reference("WF-SHIP"), Date.valueOf(LocalDate.of(2029, 1, 1)),
                Date.valueOf(LocalDate.of(2031, 1, 1)), reference("WF-WARRANTY"), ADMIN.id(),
                "2030-06-15T10:00:00Z");
        jdbc.update("INSERT INTO service_installed_asset_event (entity_id, asset_id, event_number, event_type, "
                        + "detail, actor_id, occurred_at) VALUES (?, ?, 1, 'REGISTERED', ?, ?, ?)",
                ENTITY_ID, assetId, "Workflow installed-asset fixture", ADMIN.id(), "2030-06-15T10:00:00Z");
        ticketId = tickets.openTicket(ADMIN, ENTITY_ID, new ServiceTicketOpenRequest(reference("WF-TICKET"),
                assetId, "MECHANICAL_FAILURE", "Workflow billable repair",
                new ServiceSlaPolicy(java.time.Duration.ofHours(8)), businessCalendar(),
                reference("WF-SLA"))).id();
    }

    private static BusinessHoursCalendar businessCalendar() {
        return new BusinessHoursCalendar(ZoneId.of("UTC"), Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of());
    }

    private int postedJournalCount() {
        return accounting.searchJournals(ADMIN, ENTITY_ID, "", JournalStatus.POSTED, 0, 100).entries().size();
    }

    /** Counts the bounded set of Service invoices persisted by this isolated file-H2 suite. */
    private int serviceInvoiceCount() {
        return receivables.searchInvoices(ADMIN, ENTITY_ID, "SV-", null, 0, 100).entries().size();
    }

    private ServiceBillingResult invoiceAtGate(CountDownLatch ready, CountDownLatch start, Fixture fixture) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release concurrent billing requests.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to bill Service work.", exception);
        }
        return bill(fixture);
    }

    private ServiceBillingResult bill(Fixture fixture) {
        return complete(fixture, ADMIN, ENTITY_ID);
    }

    private ServiceBillingResult complete(Fixture fixture, Actor actor, long entityId) {
        return workflow.completeAndBillServiceWork(actor, entityId, fixture.ticketId(),
                fixture.request().requestKey(), fixture.request());
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("service-billing-workflow").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }

    private static String[] contextProperties(String url) {
        return new String[]{"spring.datasource.url=" + url, "spring.datasource.username=sa",
                "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off"};
    }

    private String reference(String prefix) {
        return prefix + "-" + suffix + "-" + REFERENCE.incrementAndGet();
    }

    private String stableKey(String value) {
        return UUID.nameUUIDFromBytes((suffix + "-" + value).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString();
    }

    private record Fixture(long ticketId, ServiceBillableWorkRequest request, PricingTaxRule taxRule) {}
}