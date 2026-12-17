// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Verifies reference-keyed payment allocation replay, limits and transaction boundaries. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_allocation_reference;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration"
})
class ReceivablesPaymentAllocationReferenceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @MockitoSpyBean private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long customerId;
    private String taxCategory;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        ensureFiscalPeriod(1);
        customerId = createCustomer(1, "AR-ALLOC-REF-CUSTOMER-" + suffix);
        taxCategory = createTaxCategory(1, "AR-ALLOC-REF-VAT-" + suffix);
    }

    /** Canonical retries remain no-ops after subsequent allocations change both balances. */
    @Test
    void exactRetryDoesNotReapplyAfterLaterAllocations() {
        long invoiceId = createPostedInvoice(1, customerId, taxCategory,
                "AR-ALLOC-REF-EXACT-" + suffix, "EUR", new BigDecimal("3"), new BigDecimal("70.00"));
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-REF-PAY-" + suffix,
                "AR-ALLOC-REF-PAY-KEY-" + suffix, customerId, new BigDecimal("300.00"), "EUR", DATE);
        String firstReference = "ALLOC-001-" + suffix;
        int eventCount = count("receivables_payment_allocation_event", 1);
        int journalCount = count("accounting_journal", 1);
        int historyCount = receivables.paymentHistory(VIEWER, 1, paymentId).size();
        int auditCountBeforeAllocation = auditCount();

        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId,
                " " + firstReference.toLowerCase(java.util.Locale.ROOT) + " ", new BigDecimal("100.0"));
        var afterFirst = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(new BigDecimal("100.00"), afterFirst.allocatedAmount());
        assertEquals(new BigDecimal("200.00"), afterFirst.remainingAmount());
        assertEquals(new BigDecimal("152.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(eventCount + 1, count("receivables_payment_allocation_event", 1));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_payment_allocation_event "
                + "WHERE entity_id = ? AND allocation_reference = ?", Integer.class, 1, firstReference));
        assertEquals(paymentId, jdbc.queryForObject("SELECT payment_id FROM receivables_payment_allocation_event "
                + "WHERE entity_id = ? AND allocation_reference = ?", Long.class, 1, firstReference));
        assertEquals(invoiceId, jdbc.queryForObject("SELECT invoice_id FROM receivables_payment_allocation_event "
                + "WHERE entity_id = ? AND allocation_reference = ?", Long.class, 1, firstReference));
        assertEquals(new BigDecimal("100.00"), jdbc.queryForObject(
                "SELECT amount FROM receivables_payment_allocation_event WHERE entity_id = ? "
                        + "AND allocation_reference = ?", BigDecimal.class, 1, firstReference));
        assertEquals("EUR", jdbc.queryForObject("SELECT currency FROM receivables_payment_allocation_event "
                + "WHERE entity_id = ? AND allocation_reference = ?", String.class, 1, firstReference));
        assertEquals("admin", jdbc.queryForObject("SELECT created_by FROM receivables_payment_allocation_event "
                + "WHERE entity_id = ? AND allocation_reference = ?", String.class, 1, firstReference));
        assertTrue(jdbc.queryForObject("SELECT payload_hash FROM receivables_payment_allocation_event "
                + "WHERE entity_id = ? AND allocation_reference = ?", String.class, 1, firstReference)
                .matches("[0-9a-f]{64}"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_payment_allocation_event "
                + "WHERE entity_id = ? AND allocation_reference = ? AND created_at IS NOT NULL",
                Integer.class, 1, firstReference));

        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, firstReference,
                new BigDecimal("100.00"));
        assertEquals(new BigDecimal("100.00"), receivables.payment(VIEWER, 1, paymentId).allocatedAmount());
        assertEquals(eventCount + 1, count("receivables_payment_allocation_event", 1));
        assertEquals(historyCount + 1, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(auditCountBeforeAllocation + 1, auditCount());

        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId,
                "ALLOC-002-" + suffix, new BigDecimal("152.00"));
        var afterLaterAllocation = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(new BigDecimal("252.00"), afterLaterAllocation.allocatedAmount());
        assertEquals(new BigDecimal("48.00"), afterLaterAllocation.remainingAmount());
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        int historyAfterLaterAllocation = receivables.paymentHistory(VIEWER, 1, paymentId).size();
        int auditAfterLaterAllocation = auditCount();

        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, firstReference,
                new BigDecimal("100.00"));
        var afterReplay = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(new BigDecimal("252.00"), afterReplay.allocatedAmount());
        assertEquals(new BigDecimal("48.00"), afterReplay.remainingAmount());
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(historyAfterLaterAllocation, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(auditAfterLaterAllocation, auditCount());
        assertEquals(eventCount + 2, count("receivables_payment_allocation_event", 1));
        assertEquals(journalCount, count("accounting_journal", 1));

        IllegalArgumentException conflict = assertThrows(IllegalArgumentException.class,
                () -> receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, firstReference,
                        new BigDecimal("101.00")));
        assertTrue(conflict.getMessage().contains("different payload"));
        assertEquals(new BigDecimal("252.00"), receivables.payment(VIEWER, 1, paymentId).allocatedAmount());
        assertEquals(historyAfterLaterAllocation, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(auditAfterLaterAllocation, auditCount());
    }

    /** Reusing a reference for another payload conflicts; distinct equal amounts remain additive. */
    @Test
    void changedReferencesConflictWhileDistinctEqualAmountsAdd() {
        long firstInvoiceId = createPostedInvoice(1, customerId, taxCategory,
                "AR-ALLOC-REF-PAYLOAD-A-" + suffix, "EUR", new BigDecimal("3"), new BigDecimal("100.00"));
        long secondInvoiceId = createPostedInvoice(1, customerId, taxCategory,
                "AR-ALLOC-REF-PAYLOAD-B-" + suffix, "EUR", new BigDecimal("3"), new BigDecimal("100.00"));
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-REF-PAYLOAD-PAY-" + suffix,
                "AR-ALLOC-REF-PAYLOAD-PAY-KEY-" + suffix, customerId,
                new BigDecimal("500.00"), "EUR", DATE);
        long otherPaymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-REF-PAYLOAD-OTHER-" + suffix,
                "AR-ALLOC-REF-PAYLOAD-OTHER-KEY-" + suffix, customerId,
                new BigDecimal("200.00"), "EUR", DATE);
        String reference = "ALLOC-PAYLOAD-" + suffix;
        int eventCount = count("receivables_payment_allocation_event", 1);
        int historyCount = receivables.paymentHistory(VIEWER, 1, paymentId).size();
        int auditCountBeforeAllocation = auditCount();

        receivables.allocatePayment(ADMIN, 1, paymentId, firstInvoiceId, reference,
                new BigDecimal("100.00"));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, firstInvoiceId, reference, new BigDecimal("101.00")));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, secondInvoiceId, reference, new BigDecimal("100.00")));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                otherPaymentId, firstInvoiceId, reference, new BigDecimal("100.00")));

        String secondReference = "ALLOC-PAYLOAD-SECOND-" + suffix;
        receivables.allocatePayment(ADMIN, 1, paymentId, firstInvoiceId, secondReference,
                new BigDecimal("100.00"));
        var payment = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(new BigDecimal("200.00"), payment.allocatedAmount());
        assertEquals(new BigDecimal("300.00"), payment.remainingAmount());
        assertEquals(new BigDecimal("160.00"), receivables.invoice(VIEWER, 1, firstInvoiceId).openBalance());
        assertEquals(new BigDecimal("360.00"), receivables.invoice(VIEWER, 1, secondInvoiceId).openBalance());
        assertEquals(eventCount + 2, count("receivables_payment_allocation_event", 1));
        assertEquals(historyCount + 2, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(auditCountBeforeAllocation + 2, auditCount());
    }

    /** Invalid references and payment/invoice boundaries reject without persistence effects. */
    @Test
    void invalidReferencesAndRelationshipsDoNotCreateAllocationEvents() {
        long invoiceId = createPostedInvoice(1, customerId, taxCategory,
                "AR-ALLOC-REF-INVALID-" + suffix, "EUR", BigDecimal.ONE, new BigDecimal("125.00"));
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-REF-INVALID-PAY-" + suffix,
                "AR-ALLOC-REF-INVALID-PAY-KEY-" + suffix, customerId,
                new BigDecimal("200.00"), "EUR", DATE);
        long draftInvoiceId = receivables.createManualInvoice(ADMIN, 1,
                "AR-ALLOC-REF-DRAFT-" + suffix, "AR-ALLOC-REF-DRAFT-KEY-" + suffix,
                customerId, "EUR", DATE, "NL", invoiceLines(taxCategory));
        long otherCustomerId = createCustomer(1, "AR-ALLOC-REF-OTHER-CUSTOMER-" + suffix);
        long otherCustomerInvoiceId = createPostedInvoice(1, otherCustomerId, taxCategory,
                "AR-ALLOC-REF-OTHER-CUSTOMER-INV-" + suffix, "EUR",
                BigDecimal.ONE, new BigDecimal("125.00"));
        long foreignCurrencyInvoiceId = createLegacyForeignCurrencyPostedInvoice(1, customerId,
                taxCategory, "AR-ALLOC-REF-USD-" + suffix, "USD", BigDecimal.ONE,
                new BigDecimal("125.00"));
        String otherEntityCode = "AR-REF-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Allocation reference entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        int eventCount = count("receivables_payment_allocation_event", 1);
        int historyCount = receivables.paymentHistory(VIEWER, 1, paymentId).size();
        int auditCountBeforeRejectedCalls = auditCount();

        assertThrows(SecurityException.class, () -> receivables.allocatePayment(VIEWER, 1,
                paymentId, invoiceId, "ALLOC-VIEWER-" + suffix, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, invoiceId, " ", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, invoiceId, "-INVALID-" + suffix, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, invoiceId, "A".repeat(41), BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, invoiceId, "ALLOC-ZERO-" + suffix, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, invoiceId, "ALLOC-SCALE-" + suffix, new BigDecimal("1.001")));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, invoiceId, "ALLOC-EXCESS-" + suffix, new BigDecimal("151.00")));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, invoiceId, "ALLOC-PAYMENT-EXCESS-" + suffix, new BigDecimal("201.00")));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, draftInvoiceId, "ALLOC-DRAFT-" + suffix, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, otherCustomerInvoiceId, "ALLOC-CUSTOMER-" + suffix, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, foreignCurrencyInvoiceId, "ALLOC-CURRENCY-" + suffix, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, otherEntityId,
                paymentId, invoiceId, "ALLOC-FOREIGN-ENTITY-" + suffix, BigDecimal.ONE));

        assertEquals(eventCount, count("receivables_payment_allocation_event", 1));
        assertEquals(new BigDecimal("0.00"), receivables.payment(VIEWER, 1, paymentId).allocatedAmount());
        assertEquals(new BigDecimal("200.00"), receivables.payment(VIEWER, 1, paymentId).remainingAmount());
        assertEquals(new BigDecimal("150.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(historyCount, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(auditCountBeforeRejectedCalls, auditCount());
    }

    /** The same normalized reference is unique per entity, not across the whole database. */
    @Test
    void allocationReferencesAreScopedToTheirLegalEntity() {
        long firstInvoiceId = createPostedInvoice(1, customerId, taxCategory,
                "AR-ALLOC-REF-ENTITY-A-" + suffix, "EUR", BigDecimal.ONE, new BigDecimal("125.00"));
        long firstPaymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-REF-ENTITY-PAY-A-" + suffix,
                "AR-ALLOC-REF-ENTITY-PAY-A-KEY-" + suffix, customerId,
                new BigDecimal("200.00"), "EUR", DATE);

        String otherEntityCode = "AR-REF-B-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Allocation reference entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        ensureFiscalPeriod(otherEntityId);
        configureReceivablesAccountMappings(otherEntityId);
        long otherCustomerId = createCustomer(otherEntityId, "AR-ALLOC-REF-ENTITY-CUSTOMER-" + suffix);
        String otherTaxCategory = createTaxCategory(otherEntityId, "AR-ALLOC-REF-ENTITY-VAT-" + suffix);
        long secondInvoiceId = createPostedInvoice(otherEntityId, otherCustomerId, otherTaxCategory,
                "AR-ALLOC-REF-ENTITY-INVOICE-B-" + suffix, "EUR",
                BigDecimal.ONE, new BigDecimal("125.00"));
        long secondPaymentId = receivables.recordPayment(ADMIN, otherEntityId,
                "AR-ALLOC-REF-ENTITY-PAY-B-" + suffix, "AR-ALLOC-REF-ENTITY-PAY-B-KEY-" + suffix,
                otherCustomerId, new BigDecimal("200.00"), "EUR", DATE);
        String sharedReference = "ALLOC-ENTITY-SHARED-" + suffix;
        int firstEntityEvents = count("receivables_payment_allocation_event", 1);
        int secondEntityEvents = count("receivables_payment_allocation_event", otherEntityId);

        receivables.allocatePayment(ADMIN, 1, firstPaymentId, firstInvoiceId,
                sharedReference, new BigDecimal("100.00"));
        receivables.allocatePayment(ADMIN, otherEntityId, secondPaymentId, secondInvoiceId,
                sharedReference, new BigDecimal("100.00"));

        assertEquals(firstEntityEvents + 1, count("receivables_payment_allocation_event", 1));
        assertEquals(secondEntityEvents + 1, count("receivables_payment_allocation_event", otherEntityId));
        assertEquals(new BigDecimal("100.00"), receivables.payment(VIEWER, 1, firstPaymentId).allocatedAmount());
        assertEquals(new BigDecimal("100.00"),
                receivables.payment(VIEWER, otherEntityId, secondPaymentId).allocatedAmount());
    }

    /** Concurrent exact retries create one event; distinct references still serialize balance limits. */
    @Test
    void concurrentReferenceAllocationsAreIdempotentAndBounded() throws Exception {
        long invoiceId = createPostedInvoice(1, customerId, taxCategory,
                "AR-ALLOC-REF-CONCURRENT-" + suffix, "EUR", BigDecimal.ONE, new BigDecimal("125.00"));
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-REF-CONCURRENT-PAY-" + suffix,
                "AR-ALLOC-REF-CONCURRENT-PAY-KEY-" + suffix, customerId,
                new BigDecimal("200.00"), "EUR", DATE);
        String exactReference = "ALLOC-CONCURRENT-EXACT-" + suffix;
        int eventCount = count("receivables_payment_allocation_event", 1);
        int historyCount = receivables.paymentHistory(VIEWER, 1, paymentId).size();
        int auditCountBeforeAllocations = auditCount();

        List<Boolean> exactResults = concurrently(
                () -> allocateAndSucceed(paymentId, invoiceId, exactReference, new BigDecimal("20.00")),
                () -> allocateAndSucceed(paymentId, invoiceId, exactReference, new BigDecimal("20.00")));
        assertEquals(List.of(true, true), exactResults);
        assertEquals(eventCount + 1, count("receivables_payment_allocation_event", 1));
        assertEquals(new BigDecimal("20.00"), receivables.payment(VIEWER, 1, paymentId).allocatedAmount());
        assertEquals(new BigDecimal("180.00"), receivables.payment(VIEWER, 1, paymentId).remainingAmount());
        assertEquals(new BigDecimal("130.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(historyCount + 1, receivables.paymentHistory(VIEWER, 1, paymentId).size());

        List<Boolean> boundedResults = concurrently(
                () -> allocateAndReportConflict(paymentId, invoiceId,
                        "ALLOC-CONCURRENT-A-" + suffix, new BigDecimal("80.00")),
                () -> allocateAndReportConflict(paymentId, invoiceId,
                        "ALLOC-CONCURRENT-B-" + suffix, new BigDecimal("80.00")));
        assertEquals(1L, boundedResults.stream().filter(Boolean::booleanValue).count());
        var payment = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(new BigDecimal("100.00"), payment.allocatedAmount());
        assertEquals(new BigDecimal("100.00"), payment.remainingAmount());
        assertEquals(new BigDecimal("50.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(eventCount + 2, count("receivables_payment_allocation_event", 1));
        assertEquals(historyCount + 2, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(auditCountBeforeAllocations + 2, auditCount());
    }

    /** A late audit failure rolls back the immutable event and every balance/history write before retry. */
    @Test
    void allocationAuditFailureRollsBackEventAndAllowsExactRetry() {
        long invoiceId = createPostedInvoice(1, customerId, taxCategory,
                "AR-ALLOC-REF-ROLLBACK-" + suffix, "EUR", new BigDecimal("3"), new BigDecimal("70.00"));
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-REF-ROLLBACK-PAY-" + suffix,
                "AR-ALLOC-REF-ROLLBACK-PAY-KEY-" + suffix, customerId,
                new BigDecimal("300.00"), "EUR", DATE);
        var payment = receivables.payment(VIEWER, 1, paymentId);
        var invoice = receivables.invoice(VIEWER, 1, invoiceId);
        String reference = "ALLOC-ROLLBACK-" + suffix;
        int eventCount = count("receivables_payment_allocation_event", 1);
        int aggregateCount = count("receivables_payment_allocation", 1);
        int historyCount = receivables.paymentHistory(VIEWER, 1, paymentId).size();
        int auditCountBeforeFailure = auditCount();
        failNextAudit("Receivables payment allocated: " + payment.reference() + " -> "
                + invoice.reference() + " / " + reference);

        assertThrows(DataIntegrityViolationException.class,
                () -> receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, reference,
                        new BigDecimal("100.00")));
        assertEquals(eventCount, count("receivables_payment_allocation_event", 1));
        assertEquals(aggregateCount, count("receivables_payment_allocation", 1));
        assertEquals(historyCount, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(auditCountBeforeFailure, auditCount());
        assertEquals(new BigDecimal("300.00"), receivables.payment(VIEWER, 1, paymentId).remainingAmount());
        assertEquals(new BigDecimal("0.00"), receivables.payment(VIEWER, 1, paymentId).allocatedAmount());
        assertEquals(new BigDecimal("252.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());

        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, reference,
                new BigDecimal("100.00"));
        assertEquals(eventCount + 1, count("receivables_payment_allocation_event", 1));
        assertEquals(aggregateCount + 1, count("receivables_payment_allocation", 1));
        assertEquals(historyCount + 1, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(auditCountBeforeFailure + 1, auditCount());
        assertEquals(new BigDecimal("200.00"), receivables.payment(VIEWER, 1, paymentId).remainingAmount());
        assertEquals(new BigDecimal("152.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
    }

    private long createCustomer(long entityId, String reference) {
        long id = crm.createAccount(ADMIN, entityId, reference, reference,
                AccountType.ORGANIZATION, null, reference + "-ID", null);
        crm.setCreditStatus(ADMIN, entityId, id, CreditStatus.APPROVED);
        return id;
    }

    private String createTaxCategory(long entityId, String code) {
        pricing.createTaxCategory(ADMIN, entityId, code, "Allocation reference test VAT");
        pricing.createTaxRule(ADMIN, entityId, code, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        return code;
    }

    private long createPostedInvoice(long entityId, long accountId, String category, String reference,
                                     String currency, BigDecimal quantity, BigDecimal unitPrice) {
        long invoiceId = receivables.createManualInvoice(ADMIN, entityId, reference, reference + "-KEY",
                accountId, currency, DATE, "NL", invoiceLines(category, quantity, unitPrice));
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        return invoiceId;
    }

    /** Models an already-posted foreign-currency invoice from before the posting guard. */
    private long createLegacyForeignCurrencyPostedInvoice(long entityId, long accountId, String category,
                                                          String reference, String currency,
                                                          BigDecimal quantity, BigDecimal unitPrice) {
        long invoiceId = createPostedInvoice(entityId, accountId, category, reference, "EUR",
                quantity, unitPrice);
        jdbc.update("UPDATE receivables_invoice SET currency = ? WHERE entity_id = ? AND id = ?",
                currency, entityId, invoiceId);
        return invoiceId;
    }

    private List<ManualInvoiceLineRequest> invoiceLines(String category) {
        return invoiceLines(category, new BigDecimal("3"), new BigDecimal("100.00"));
    }

    private List<ManualInvoiceLineRequest> invoiceLines(String category, BigDecimal quantity, BigDecimal unitPrice) {
        return List.of(new ManualInvoiceLineRequest(null, "Payment allocation reference test",
                quantity, unitPrice, category));
    }

    private void ensureFiscalPeriod(long entityId) {
        if (platform.fiscalPeriods(ADMIN, entityId).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, entityId, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
    }

    private void configureReceivablesAccountMappings(long entityId) {
        long cash = accounting.createAccount(ADMIN, entityId, "1000", "Cash",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long receivable = accounting.createAccount(ADMIN, entityId, "1100", "Accounts receivable",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long revenue = accounting.createAccount(ADMIN, entityId, "4000", "Revenue",
                org.kitchensink.erp.accounting.api.AccountType.REVENUE, null);
        long outputVat = accounting.createAccount(ADMIN, entityId, "2100", "Output VAT",
                org.kitchensink.erp.accounting.api.AccountType.LIABILITY, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_RECEIVABLE, receivable);
        accounting.mapAccount(ADMIN, entityId, AccountRole.REVENUE, revenue);
        accounting.mapAccount(ADMIN, entityId, AccountRole.OUTPUT_VAT, outputVat);
    }

    private int count(String table, long entityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?",
                Integer.class, entityId);
    }

    private int auditCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
    }

    private void failNextAudit(String description) {
        doThrow(new DataIntegrityViolationException("Injected late audit failure"))
                .doCallRealMethod()
                .when(platform)
                .recordAuditEvent(ADMIN, description);
    }

    private boolean allocateAndSucceed(long paymentId, long invoiceId, String reference, BigDecimal amount) {
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, reference, amount);
        return true;
    }

    private boolean allocateAndReportConflict(long paymentId, long invoiceId,
                                              String reference, BigDecimal amount) {
        try {
            receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, reference, amount);
            return true;
        } catch (IllegalArgumentException expectedConflict) {
            return false;
        }
    }

    /** Starts two independent public-service transactions together. */
    private <T> List<T> concurrently(Callable<T> first, Callable<T> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<T> firstTask = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to start the first allocation.");
            }
            return first.call();
        };
        Callable<T> secondTask = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to start the second allocation.");
            }
            return second.call();
        };
        try {
            Future<T> firstResult = executor.submit(firstTask);
            Future<T> secondResult = executor.submit(secondTask);
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Both allocation requests should be ready.");
            start.countDown();
            return List.of(firstResult.get(20, TimeUnit.SECONDS), secondResult.get(20, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "Allocation request workers should terminate.");
        }
    }
}