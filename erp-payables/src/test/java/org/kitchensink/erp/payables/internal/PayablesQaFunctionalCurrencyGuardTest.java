// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposal;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.platform.api.AuditEntry;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies that new Payables postings use the owning entity's functional currency. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_qa_functional_currency_guard;DB_CLOSE_DELAY=-1",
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
class PayablesQaFunctionalCurrencyGuardTest {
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

    /** Creates the EUR supplier, catalog, tax, and open-period fixtures. */
    @BeforeEach
    void setUp() {
        ensureProcurementApprover();
        suffix = Integer.toString(RUN.incrementAndGet());
        ensureOpenPeriod(1, "FY30");
        supplierId = createSupplier(1, "BASE");
        String family = "AP-FX-FAM-" + suffix;
        String category = "AP-FX-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, family);
        catalog.createCategory(ADMIN, 1, category, category, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "AP-FX-SKU-" + suffix, "Payables FX item " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "AP-FX-VAT20-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Exclusive 20 percent VAT");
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

    /** A foreign expense draft remains available but cannot post to the EUR ledger. */
    @Test
    void foreignExpenseInvoiceCannotPost() {
        String expenseReference = "AP-FX-EXP-" + suffix;
        long expenseId = payables.createExpenseInvoice(ADMIN, 1, expenseReference,
                expenseReference + "-KEY", supplierId, DATE, expenseReference + "-SUP", "USD", null,
                List.of(new ExpenseLineRequest("Foreign service", new BigDecimal("100.00"), taxCategory)));
        payables.submitForApproval(ADMIN, 1, expenseId, null);
        payables.approve(ADMIN, 1, expenseId, "Approve foreign expense draft");
        PayableInvoice approvedExpense = payables.invoice(VIEWER, 1, expenseId);
        assertEquals(PayableInvoiceStatus.APPROVED, approvedExpense.status());
        assertEquals("USD", approvedExpense.currency());
        assertInvoicePostRejectedWithoutEffects(expenseId, expenseReference, approvedExpense);
    }

    /** A foreign-currency PO invoice can be matched and approved but cannot post to the EUR ledger. */
    @Test
    void foreignPurchaseOrderInvoiceCannotPost() {
        long orderId = receivedOrder("USD", new BigDecimal("100.00"));
        String invoiceReference = "AP-FX-PO-INV-" + suffix;
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, invoiceReference,
                invoiceReference + "-KEY", supplierId, orderId, DATE, invoiceReference + "-SUP",
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("100.00"),
                        taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        PayableInvoice approvedPurchaseInvoice = payables.invoice(VIEWER, 1, invoiceId);
        assertEquals(PayableInvoiceStatus.APPROVED, approvedPurchaseInvoice.status());
        assertEquals("USD", approvedPurchaseInvoice.currency());
        assertInvoicePostRejectedWithoutEffects(invoiceId, invoiceReference, approvedPurchaseInvoice);
    }

    /** Currency checks use the actual entity currency and keep exact supported retries intact. */
    @Test
    void paymentPostingRejectsOnlyCurrencyDifferentFromEntityFunctionalCurrency() {
        String foreignReference = "AP-FX-USD-PAY-" + suffix;
        List<AuditEntry> auditBeforeForeignRequest = platform.audit(ADMIN);
        List<?> eurBalanceBeforeForeignRequest = accounting.trialBalance(VIEWER, 1, DATE);
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                foreignReference, foreignReference + "-KEY", supplierId,
                new BigDecimal("100.00"), "USD", DATE));
        assertEquals(0, payables.searchPayments(VIEWER, 1, foreignReference, null, 0, 10).total());
        assertEquals(0, accounting.searchJournals(VIEWER, 1, foreignReference, null, 0, 10)
                .entries().size());
        assertEquals(eurBalanceBeforeForeignRequest, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(auditBeforeForeignRequest, platform.audit(ADMIN));

        String eurReference = "AP-FX-EUR-PAY-" + suffix;
        String eurKey = eurReference + "-KEY";
        long eurPaymentId = payables.recordPayment(ADMIN, 1, eurReference, eurKey, supplierId,
                new BigDecimal("100.00"), "EUR", DATE);
        assertEquals(eurPaymentId, payables.recordPayment(ADMIN, 1, eurReference, eurKey, supplierId,
                new BigDecimal("100.00"), "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN, 1,
                eurReference, eurKey, supplierId, new BigDecimal("101.00"), "EUR", DATE));

        EntitySupplier usdEntity = createUsdEntity();
        String usdReference = "AP-FX-ENTITY-USD-PAY-" + suffix;
        String usdKey = usdReference + "-KEY";
        long usdPaymentId = payables.recordPayment(ADMIN, usdEntity.entityId(), usdReference, usdKey,
                usdEntity.supplierId(), new BigDecimal("100.00"), "USD", DATE);
        assertEquals(usdPaymentId, payables.recordPayment(ADMIN, usdEntity.entityId(), usdReference,
                usdKey, usdEntity.supplierId(), new BigDecimal("100.00"), "USD", DATE));
        assertThrows(IllegalArgumentException.class, () -> payables.recordPayment(ADMIN,
                usdEntity.entityId(), usdReference + "-EUR", usdKey + "-EUR", usdEntity.supplierId(),
                new BigDecimal("100.00"), "EUR", DATE));
        assertEquals(1, payables.searchPayments(VIEWER, usdEntity.entityId(), usdReference, null, 0, 10)
                .total());
        assertEquals(0, payables.searchPayments(VIEWER, usdEntity.entityId(), usdReference + "-EUR",
                null, 0, 10).total());
    }

    /** A legacy foreign invoice proposal remains unchanged when its payment cannot post. */
    @Test
    void foreignLegacyProposalExecutionLeavesProposalAndLedgerUntouched() {
        String invoiceReference = "AP-FX-LEGACY-INV-" + suffix;
        long invoiceId = payables.createExpenseInvoice(ADMIN, 1, invoiceReference,
                invoiceReference + "-KEY", supplierId, DATE, invoiceReference + "-SUP", "EUR", null,
                List.of(new ExpenseLineRequest("Previously posted service", new BigDecimal("100.00"),
                        taxCategory)));
        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        payables.approve(ADMIN, 1, invoiceId, "Approve legacy proposal fixture");
        payables.postInvoice(ADMIN, 1, invoiceId);

        // Model a pre-guard posted foreign invoice without changing its historical journal.
        jdbc.update("UPDATE payables_invoice SET currency = 'USD' WHERE entity_id = 1 AND id = ?", invoiceId);
        PayableInvoice legacyInvoice = payables.invoice(VIEWER, 1, invoiceId);
        String proposalReference = "AP-FX-LEGACY-PROP-" + suffix;
        long proposalId = payables.createPaymentProposal(ADMIN, 1, proposalReference,
                proposalReference + "-KEY", DATE, supplierId, List.of(invoiceId));
        PaymentProposal draft = payables.paymentProposal(VIEWER, 1, proposalId);
        assertEquals("USD", draft.currency());

        List<AuditEntry> auditBeforeExecution = platform.audit(ADMIN);
        List<?> balanceBeforeExecution = accounting.trialBalance(VIEWER, 1, DATE);
        assertThrows(IllegalArgumentException.class, () -> payables.executePaymentProposal(ADMIN, 1,
                proposalId, proposalReference + "-PAY", proposalReference + "-PAY-KEY", DATE));

        assertEquals(draft, payables.paymentProposal(VIEWER, 1, proposalId));
        assertEquals(PaymentProposalStatus.DRAFT, payables.paymentProposal(VIEWER, 1, proposalId).status());
        assertEquals(legacyInvoice, payables.invoice(VIEWER, 1, invoiceId));
        assertEquals(0, payables.searchPayments(VIEWER, 1, proposalReference + "-PAY", null, 0, 10)
                .total());
        assertEquals(0, accounting.searchJournals(VIEWER, 1, proposalReference + "-PAY", null, 0, 10)
                .entries().size());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM payables_payment_allocation "
                + "WHERE entity_id = 1 AND invoice_id = ?", Integer.class, invoiceId));
        assertEquals(balanceBeforeExecution, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(auditBeforeExecution, platform.audit(ADMIN));
    }

    private void assertInvoicePostRejectedWithoutEffects(long invoiceId, String reference,
                                                        PayableInvoice approvedInvoice) {
        List<?> historyBefore = payables.invoiceHistory(VIEWER, 1, invoiceId);
        List<?> balanceBefore = accounting.trialBalance(VIEWER, 1, DATE);
        List<AuditEntry> auditBefore = platform.audit(ADMIN);
        assertThrows(IllegalArgumentException.class, () -> payables.postInvoice(ADMIN, 1, invoiceId));
        assertEquals(approvedInvoice, payables.invoice(VIEWER, 1, invoiceId));
        assertEquals(historyBefore, payables.invoiceHistory(VIEWER, 1, invoiceId));
        assertEquals(0, accounting.searchJournals(VIEWER, 1, reference, null, 0, 10)
                .entries().size());
        assertEquals(balanceBefore, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(auditBefore, platform.audit(ADMIN));
    }

    private long receivedOrder(String currency, BigDecimal unitPrice) {
        String token = suffix + "-" + currency;
        if (!currency.equals("EUR")) {
            pricing.setFxRate(ADMIN, 1, currency, "EUR", DATE.minusDays(1), new BigDecimal("0.90000000"));
        }
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, "AP-FX-PO-" + token, supplierId,
                currency, DATE, List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        unitPrice, "Foreign-currency Payables test item")));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within supplier limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "AP-FX-ACK-" + token, DATE);
        procurement.recordReceipt(ADMIN, 1, orderId, "AP-FX-RECEIPT-" + token,
                "AP-FX-RECEIPT-KEY-" + token, DATE,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        return orderId;
    }

    private EntitySupplier createUsdEntity() {
        String code = "AP-FX-USD-" + suffix;
        platform.createLegalEntity(ADMIN, code, "Payables USD entity " + suffix, "USD");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(code)).findFirst().orElseThrow().id();
        ensureOpenPeriod(entityId, "FY30");
        long ap = accounting.createAccount(ADMIN, entityId, "AP-FX-AP", "Accounts payable",
                org.kitchensink.erp.accounting.api.AccountType.LIABILITY, null);
        long cash = accounting.createAccount(ADMIN, entityId, "AP-FX-CASH", "Cash",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_PAYABLE, ap);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        return new EntitySupplier(entityId, createSupplier(entityId, "USD"));
    }

    private long createSupplier(long entityId, String token) {
        return crm.createAccount(ADMIN, entityId, "AP-FX-SUP-" + token + "-" + suffix,
                "Payables currency supplier " + token + " " + suffix, AccountType.ORGANIZATION,
                null, null, "AP-FX-VENDOR-" + token + "-" + suffix);
    }

    private void ensureOpenPeriod(long entityId, String name) {
        if (platform.fiscalPeriods(ADMIN, entityId).stream().noneMatch(period -> period.name().equals(name))) {
            platform.createFiscalPeriod(ADMIN, entityId, name, LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
    }

    private record EntitySupplier(long entityId, long supplierId) {}
}