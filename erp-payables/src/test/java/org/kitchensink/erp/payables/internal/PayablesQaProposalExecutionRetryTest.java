// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Independently checks that retrying an executed payment proposal cannot post twice. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_qa_proposal_retry;DB_CLOSE_DELAY=-1",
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
@Transactional
@Rollback
class PayablesQaProposalExecutionRetryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final String SUFFIX = "QA-PROPOSAL-RETRY";

    @Autowired private PayablesService payables;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private ProcurementService procurement;
    @Autowired private JdbcTemplate jdbc;

    private long supplierId;
    private long skuId;
    private String taxCategory;

    /** Creates the supplier, SKU and tax fixtures needed for a posted PO invoice. */
    @BeforeEach
    void setUp() {
        ensureProcurementApprover();
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        supplierId = crm.createAccount(ADMIN, 1, SUFFIX + "-SUP", "QA proposal supplier",
                AccountType.ORGANIZATION, null, null, SUFFIX + "-VENDOR");
        String family = SUFFIX + "-FAMILY";
        String category = SUFFIX + "-CATEGORY";
        catalog.createFamily(ADMIN, 1, family, family);
        catalog.createCategory(ADMIN, 1, category, category, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, SUFFIX + "-SKU", "QA proposal SKU",
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = SUFFIX + "-VAT20";
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "QA exclusive 20 percent VAT");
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

    /** A duplicate execute command is rejected without creating another payment or ledger movement. */
    @Test
    void executingTheSameProposalTwiceDoesNotDuplicatePaymentOrPosting() {
        long invoiceId = postedInvoice();
        long proposalId = payables.createPaymentProposal(ADMIN, 1, SUFFIX + "-PROPOSAL",
                SUFFIX + "-PROPOSAL-KEY", DATE, supplierId, List.of(invoiceId));
        String paymentReference = SUFFIX + "-PAYMENT";
        String paymentSourceKey = SUFFIX + "-PAYMENT-KEY";

        long paymentId = payables.executePaymentProposal(ADMIN, 1, proposalId,
                paymentReference, paymentSourceKey, DATE);
        List<TrialBalanceRow> balanceAfterFirstExecution = accounting.trialBalance(VIEWER, 1, DATE);
        assertEquals(PaymentProposalStatus.EXECUTED,
                payables.paymentProposal(VIEWER, 1, proposalId).status());
        assertEquals(new BigDecimal("48.00"), payables.payment(VIEWER, 1, paymentId).amount());
        assertEquals(PayablePaymentStatus.ALLOCATED, payables.payment(VIEWER, 1, paymentId).status());
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());

        assertThrows(IllegalArgumentException.class, () -> payables.executePaymentProposal(ADMIN, 1,
                proposalId, paymentReference, paymentSourceKey, DATE));

        assertEquals(PaymentProposalStatus.EXECUTED,
                payables.paymentProposal(VIEWER, 1, proposalId).status());
        assertEquals(1, payables.searchPayments(VIEWER, 1, paymentReference, null, 0, 10).total());
        assertEquals(balanceAfterFirstExecution, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(new BigDecimal("0.00"), payables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(new BigDecimal("0.00"), payables.supplierOpenBalance(VIEWER, 1, supplierId));
    }

    private long postedInvoice() {
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, SUFFIX + "-PO", supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("40.00"), "QA proposal item")));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "QA order approved");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, SUFFIX + "-ACK", DATE);
        procurement.recordReceipt(ADMIN, 1, orderId, SUFFIX + "-RECEIPT", SUFFIX + "-RECEIPT-KEY", DATE,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));

        long inventory = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INVENTORY).id();
        long accrual = accounting.requireMappedAccount(ADMIN, 1, AccountRole.RECEIPT_ACCRUAL).id();
        accounting.postBalanced(ADMIN, 1, "QA-AP-ACCRUAL", "RECEIPT-ACCRUAL", SUFFIX + "-ACCRUAL-KEY",
                DATE, "QA prior receipt accrual",
                List.of(new JournalLineRequest(inventory, new BigDecimal("40.00"), new BigDecimal("0.00"),
                                null, "Inventory receipt"),
                        new JournalLineRequest(accrual, new BigDecimal("0.00"), new BigDecimal("40.00"),
                                null, "Receipt accrual")));

        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, SUFFIX + "-INVOICE", SUFFIX + "-INVOICE-KEY",
                supplierId, orderId, DATE, SUFFIX + "-SUPPLIER-INVOICE",
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("40.00"),
                        taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }
}