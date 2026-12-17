// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies competing payment-batch reservations and cross-module reversal rollback. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_batch_atomicity;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration"
})
class PayablesBatchAtomicityTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private PayablesService payables;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private ProcurementService procurement;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long supplierId;
    private long skuId;
    private String taxCategory;

    @BeforeEach
    void setUp() {
        ensureProcurementApprover();
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        supplierId = crm.createAccount(ADMIN, 1, "AT-SUP-" + suffix, "Atomicity supplier " + suffix,
                AccountType.ORGANIZATION, null, null, "AT-VENDOR-" + suffix);
        String family = "AT-FAM-" + suffix;
        String category = "AT-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Atomicity family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Atomicity category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "AT-SKU-" + suffix, "Atomicity part " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "AT-VAT20-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Exclusive 20 percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
    }

    private void ensureProcurementApprover() {
        try {
            platform.localActor(APPROVER.id());
        } catch (IllegalArgumentException ex) {
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
        }
    }

    @Test
    void concurrentReservationsCannotClaimTheSameInvoice() throws Exception {
        long invoiceId = postedInvoice(new BigDecimal("6"), "RACE");
        long firstProposalId = createProposal("RACE-ONE", invoiceId);
        long secondProposalId = createProposal("RACE-TWO", invoiceId);
        String reference = "AT-BATCH-RACE-" + suffix;
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> firstAttempt = () -> reserveAfterStart(ready, start, firstProposalId, reference);
        Callable<Boolean> secondAttempt = () -> reserveAfterStart(ready, start, secondProposalId, reference);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(firstAttempt);
            var second = executor.submit(secondAttempt);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(first.get(15, TimeUnit.SECONDS) != second.get(15, TimeUnit.SECONDS));
        }

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM payables_payment_proposal_reservation "
                + "WHERE entity_id = 1 AND reservation_reference = ?", Integer.class, reference));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) "
                + "FROM payables_payment_proposal_reservation_invoice i "
                + "JOIN payables_payment_proposal_reservation r ON r.entity_id = i.entity_id "
                + "AND r.id = i.reservation_id WHERE i.entity_id = 1 AND i.invoice_id = ? "
                + "AND r.reservation_reference = ?", Integer.class, invoiceId, reference));
    }

    @Test
    void accountingFailureDuringProposalReversalRollsBackAllEffects() {
        long invoiceId = postedInvoice(new BigDecimal("7"), "ROLLBACK");
        long proposalId = createProposal("ROLLBACK", invoiceId);
        String reservationReference = "AT-BATCH-ROLLBACK-" + suffix;
        payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId, reservationReference);
        var payment = payables.executeReservedPaymentProposal(ADMIN, 1, proposalId,
                reservationReference, DATE);
        int journalCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                + "WHERE entity_id = 1", Integer.class);
        jdbc.execute("ALTER TABLE payables_payment_proposal_reversal ADD CONSTRAINT "
                + "payables_test_reversal_failure_ck CHECK (reversal_journal_id < 0)");
        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> payables.reverseExecutedPaymentProposal(ADMIN, 1, proposalId, payment.id(),
                            reservationReference, DATE.plusDays(1), "Injected persistence failure"));
        } finally {
            jdbc.execute("ALTER TABLE payables_payment_proposal_reversal "
                    + "DROP CONSTRAINT payables_test_reversal_failure_ck");
        }

        assertEquals(journalCount, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                + "WHERE entity_id = 1", Integer.class));
        assertEquals("POSTED", accounting.journal(VIEWER, 1, payment.journalId()).status().name());
        assertEquals(PaymentProposalStatus.EXECUTED,
                payables.paymentProposal(VIEWER, 1, proposalId).status());
        assertTrue(payables.paymentProposalReversal(VIEWER, 1, proposalId).isEmpty());
        assertEquals(BigDecimal.ZERO.setScale(2), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM payables_payment_allocation_reversal "
                + "WHERE entity_id = 1 AND payment_id = ?", Integer.class, payment.id()));

        var reversal = payables.reverseExecutedPaymentProposal(ADMIN, 1, proposalId, payment.id(),
                reservationReference, DATE.plusDays(1), "Injected persistence failure");
        assertEquals(payment.id(), reversal.payablePaymentId());
        assertEquals(journalCount + 1, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                + "WHERE entity_id = 1", Integer.class));
        assertEquals(new BigDecimal("336.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(reversal, payables.reverseExecutedPaymentProposal(ADMIN, 1, proposalId, payment.id(),
                reservationReference, DATE.plusDays(1), "Injected persistence failure"));
        assertEquals(journalCount + 1, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                + "WHERE entity_id = 1", Integer.class));
    }

    private boolean reserveAfterStart(CountDownLatch ready, CountDownLatch start,
                                      long proposalId, String reference) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent reservation test did not start.");
        }
        try {
            payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId, reference);
            return true;
        } catch (IllegalArgumentException rejected) {
            return false;
        }
    }

    private long postedInvoice(BigDecimal quantity, String token) {
        BigDecimal unitPrice = new BigDecimal("40.00");
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, "AT-PO-" + suffix + "-" + token,
                supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, "EA", unitPrice,
                        "Atomicity invoice " + token)));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "AT-ACK-" + suffix + "-" + token, DATE);
        procurement.recordReceipt(ADMIN, 1, orderId, "AT-RECEIPT-" + suffix + "-" + token,
                "AT-RECEIPT-KEY-" + suffix + "-" + token, DATE,
                List.of(new PurchaseReceiptLineRequest(1, quantity, "EA", null, null)));
        BigDecimal net = quantity.multiply(unitPrice).setScale(2);
        long inventory = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INVENTORY).id();
        long accrual = accounting.requireMappedAccount(ADMIN, 1, AccountRole.RECEIPT_ACCRUAL).id();
        String accrualReference = "AT-ACC-" + suffix + "-" + token;
        accounting.postBalanced(ADMIN, 1, accrualReference, "RECEIPT-ACCRUAL", accrualReference,
                DATE, "Prior receipt accrual for atomicity test",
                List.of(new JournalLineRequest(inventory, net, BigDecimal.ZERO.setScale(2), null,
                                "Inventory receipt"),
                        new JournalLineRequest(accrual, BigDecimal.ZERO.setScale(2), net, null,
                                "Receipt accrual")));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AT-INV-" + suffix + "-" + token,
                "AT-INV-KEY-" + suffix + "-" + token, supplierId, orderId, DATE,
                "AT-SUP-INV-" + suffix + "-" + token,
                List.of(new PayableInvoiceLineRequest(1, quantity, unitPrice, taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private long createProposal(String token, long invoiceId) {
        return payables.createPaymentProposal(ADMIN, 1, "AT-PROP-" + suffix + "-" + token,
                "AT-PROP-KEY-" + suffix + "-" + token, DATE, null, List.of(invoiceId));
    }
}