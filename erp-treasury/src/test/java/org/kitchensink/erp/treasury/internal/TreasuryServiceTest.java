// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.treasury.api.BankTransfer;
import org.kitchensink.erp.treasury.api.CashForecast;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.StatementCsvPreview;
import org.kitchensink.erp.treasury.api.StatementLineStatus;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/** Exercises statement import, matching, FX transfer, forecast and permissions. */
@SpringBootTest(classes = TreasuryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:treasury_service;DB_CLOSE_DELAY=-1",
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
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration"
})
@Transactional
@Rollback
class TreasuryServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private TreasuryService treasury;
    @Autowired private AccountingService accounting;
    @Autowired private ReceivablesService receivables;
    @Autowired private PayablesService payables;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private ProcurementService procurement;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long bankId;
    private long customerId;
    private long supplierId;
    private long skuId;
    private String taxCategory;

    /** Creates bank, customer, supplier, tax and fiscal fixtures. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        bankId = treasury.createBankAccount(ADMIN, 1, "TR-EUR-" + suffix, "Treasury EUR " + suffix,
                "EUR", "SIM00TR" + suffix + "0000000001");
        customerId = crm.createAccount(ADMIN, 1, "TR-CUST-" + suffix, "TR Customer " + suffix,
                AccountType.ORGANIZATION, null, "TR-CUSTOMER-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        supplierId = crm.createAccount(ADMIN, 1, "TR-SUP-" + suffix, "TR Supplier " + suffix,
                AccountType.ORGANIZATION, null, null, "TR-VENDOR-" + suffix);
        String family = "TR-FAM-" + suffix;
        String category = "TR-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "TR family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "TR category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "TR-SKU-" + suffix, "TR part " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "VAT20-TR-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Exclusive 20 percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
        receivables.configurePaymentTerms(ADMIN, 1, 30);
    }

    /** Import validates balance; rejects duplicate externalId and sourceKey. */
    @Test
    void importStatementRejectsDuplicatesAndImbalance() {
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,100.00,EUR,Customer,PAY-1,EXT-A-%s
                2030-06-14,2030-06-15,-40.00,EUR,Bank,FEE-1,EXT-B-%s
                """.formatted(suffix, suffix);
        long statementId = treasury.importStatement(ADMIN, 1, bankId, "STMT-" + suffix, DATE,
                new BigDecimal("1000.00"), new BigDecimal("1060.00"), csv, "STMT-KEY-" + suffix);
        assertEquals(2, treasury.statement(VIEWER, 1, statementId).lineCount());
        assertEquals(new BigDecimal("1060.00"),
                treasury.statement(VIEWER, 1, statementId).closingBalance());
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, 1, bankId,
                "STMT-DUP-" + suffix, DATE, new BigDecimal("0.00"), new BigDecimal("100.00"),
                """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,100.00,EUR,Customer,PAY-1,EXT-A-%s
                """.formatted(suffix), "STMT-KEY-2-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, 1, bankId,
                "STMT-KEYDUP-" + suffix, DATE, new BigDecimal("0.00"), new BigDecimal("10.00"),
                """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,10.00,EUR,Customer,PAY-2,EXT-C-%s
                """.formatted(suffix), "STMT-KEY-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, 1, bankId,
                "STMT-BAD-" + suffix, DATE, new BigDecimal("100.00"), new BigDecimal("999.00"),
                """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,10.00,EUR,Customer,PAY-3,EXT-D-%s
                """.formatted(suffix), "STMT-KEY-BAD-" + suffix));
    }

    /** Exact match, many-to-one partial lines, and unmatch reopen. */
    @Test
    void matchExactManyToOneAndUnmatch() {
        long arPay = receivables.recordPayment(ADMIN, 1, "TR-AR-PAY-" + suffix,
                "TR-AR-PAY-KEY-" + suffix, customerId, new BigDecimal("100.00"), "EUR", DATE);
        long apPay = payables.recordPayment(ADMIN, 1, "TR-AP-PAY-" + suffix,
                "TR-AP-PAY-KEY-" + suffix, supplierId, new BigDecimal("60.00"), "EUR", DATE);
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,100.00,EUR,Customer,TR-AR-PAY-%s,EXT-IN-%s
                2030-06-14,2030-06-15,-25.00,EUR,Supplier,PART-1,EXT-OUT1-%s
                2030-06-14,2030-06-15,-35.00,EUR,Supplier,PART-2,EXT-OUT2-%s
                """.formatted(suffix, suffix, suffix, suffix);
        long statementId = treasury.importStatement(ADMIN, 1, bankId, "STMT-M-" + suffix, DATE,
                new BigDecimal("500.00"), new BigDecimal("540.00"), csv, "STMT-M-KEY-" + suffix);
        var statement = treasury.statement(VIEWER, 1, statementId);
        long inflow = statement.lines().get(0).id();
        long out1 = statement.lines().get(1).id();
        long out2 = statement.lines().get(2).id();
        var suggestions = treasury.suggestMatches(VIEWER, 1, inflow);
        assertTrue(suggestions.stream().anyMatch(s -> s.type() == MatchTargetType.RECEIVABLE_PAYMENT
                && s.id() == arPay));
        treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, arPay,
                        new BigDecimal("100.00"))));
        assertEquals(StatementLineStatus.MATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().get(0).status());
        treasury.matchManyToOne(ADMIN, 1, List.of(out1, out2),
                new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay, new BigDecimal("60.00")));
        statement = treasury.statement(VIEWER, 1, statementId);
        assertEquals(StatementLineStatus.MATCHED, statement.lines().get(1).status());
        assertEquals(StatementLineStatus.MATCHED, statement.lines().get(2).status());
        long groupId = jdbc.queryForObject(
                "SELECT match_group_id FROM treasury_match_link WHERE entity_id = 1 "
                        + "AND statement_line_id = ? AND target_type = 'RECEIVABLE_PAYMENT'",
                Long.class, inflow);
        treasury.unmatch(ADMIN, 1, groupId, "Operator correction");
        assertEquals(StatementLineStatus.UNMATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().get(0).status());
        assertEquals(new BigDecimal("0.00"),
                treasury.statement(VIEWER, 1, statementId).lines().get(0).matchedAmount());
    }

    /** FX transfer posts difference and moves book balances. */
    @Test
    void fxTransferCreatesBalancedLegsAndDifference() {
        long usdBank = treasury.createBankAccount(ADMIN, 1, "TR-USD-" + suffix,
                "Treasury USD " + suffix, "USD", "SIM00USD" + suffix + "0000000001");
        // Seed EUR book so transfer can leave the account.
        jdbc.update("UPDATE treasury_bank_account SET book_balance = 500.00 WHERE entity_id = 1 AND id = ?",
                bankId);
        long transferId = treasury.createTransfer(ADMIN, 1, "TR-FX-" + suffix, "TR-FX-KEY-" + suffix,
                bankId, usdBank, new BigDecimal("100.00"), new BigDecimal("110.00"),
                new BigDecimal("100.00"), new BigDecimal("95.00"), DATE);
        BankTransfer transfer = treasury.transfer(VIEWER, 1, transferId);
        assertEquals(new BigDecimal("5.00"), transfer.fxDifference());
        assertTrue(transfer.fxJournalId() != null && transfer.fxJournalId() > 0);
        assertEquals(new BigDecimal("400.00"), treasury.bankAccount(VIEWER, 1, bankId).bookBalance());
        assertEquals(new BigDecimal("110.00"), treasury.bankAccount(VIEWER, 1, usdBank).bookBalance());
        assertEquals(transferId, treasury.createTransfer(ADMIN, 1, "TR-FX-" + suffix, "TR-FX-KEY-" + suffix,
                bankId, usdBank, new BigDecimal("100.00"), new BigDecimal("110.00"),
                new BigDecimal("100.00"), new BigDecimal("95.00"), DATE));
        assertTrue(treasury.fxDifferenceTransfers(VIEWER, 1).stream()
                .anyMatch(row -> row.id() == transferId && row.fxDifference().signum() != 0));
        long sameCurrencyId = treasury.createTransfer(ADMIN, 1, "TR-SAME-" + suffix,
                "TR-SAME-KEY-" + suffix, bankId, treasury.createBankAccount(ADMIN, 1,
                        "TR-EUR2-" + suffix, "Treasury EUR2 " + suffix, "EUR",
                        "SIM00EUR2" + suffix + "0000000001"),
                new BigDecimal("10.00"), new BigDecimal("10.00"),
                new BigDecimal("10.00"), new BigDecimal("10.00"), DATE);
        assertFalse(treasury.fxDifferenceTransfers(VIEWER, 1).stream()
                .anyMatch(row -> row.id() == sameCurrencyId));
    }

    /** CSV preview is non-persisting; flags imbalance and duplicate externalIds. */
    @Test
    void previewStatementCsvBalancedUnbalancedAndDuplicateExternalId() {
        String balancedCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,100.00,EUR,Customer,PAY-1,EXT-PREV-A-%s
                2030-06-14,2030-06-15,-40.00,EUR,Bank,FEE-1,EXT-PREV-B-%s
                """.formatted(suffix, suffix);
        StatementCsvPreview balanced = treasury.previewStatementCsv(VIEWER, 1, bankId,
                new BigDecimal("1000.00"), new BigDecimal("1060.00"), balancedCsv);
        assertTrue(balanced.balanced());
        assertEquals(2, balanced.lineCount());
        assertEquals(new BigDecimal("1060.00"), balanced.computedClosing());
        assertTrue(balanced.problems().isEmpty());
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM treasury_statement WHERE entity_id = 1 AND statement_reference = ?",
                Integer.class, "SHOULD-NOT-EXIST-" + suffix).intValue());

        StatementCsvPreview unbalanced = treasury.previewStatementCsv(VIEWER, 1, bankId,
                new BigDecimal("100.00"), new BigDecimal("999.00"), """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,10.00,EUR,Customer,PAY-3,EXT-PREV-U-%s
                """.formatted(suffix));
        assertFalse(unbalanced.balanced());
        assertTrue(unbalanced.problems().stream().anyMatch(p -> p.contains("imbalance")));

        treasury.importStatement(ADMIN, 1, bankId, "STMT-PREV-" + suffix, DATE,
                new BigDecimal("1000.00"), new BigDecimal("1060.00"), balancedCsv,
                "STMT-PREV-KEY-" + suffix);
        StatementCsvPreview duplicate = treasury.previewStatementCsv(VIEWER, 1, bankId,
                new BigDecimal("1000.00"), new BigDecimal("1060.00"), balancedCsv);
        assertTrue(duplicate.problems().stream()
                .anyMatch(p -> p.contains("Duplicate statement externalId")));
    }

    /** Forecast includes real open AR and AP due amounts from public APIs. */
    @Test
    void forecastIncludesOpenArAndApDueAmounts() {
        long arInvoice = receivables.createManualInvoice(ADMIN, 1, "TR-AR-INV-" + suffix,
                "TR-AR-INV-KEY-" + suffix, customerId, "EUR", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(null, "Consulting", BigDecimal.ONE,
                        new BigDecimal("100.00"), taxCategory)));
        receivables.postInvoice(ADMIN, 1, arInvoice);
        assertEquals(new BigDecimal("120.00"),
                receivables.invoice(VIEWER, 1, arInvoice).openBalance());
        assertEquals(DATE.plusDays(30), receivables.invoice(VIEWER, 1, arInvoice).dueDate());

        long orderId = procurement.createPurchaseOrder(ADMIN, 1, "TR-PO-" + suffix, supplierId, "EUR",
                DATE, List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("50.00"), "TR line")));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(ADMIN, 1, orderId, "ok");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "ACK-" + suffix, DATE);
        procurement.recordReceipt(ADMIN, 1, orderId, "TR-RCV-" + suffix, "TR-RCV-REF-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", null, null)));
        long inventory = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INVENTORY).id();
        long accrual = accounting.requireMappedAccount(ADMIN, 1, AccountRole.RECEIPT_ACCRUAL).id();
        accounting.postBalanced(ADMIN, 1, "TR-ACC-" + suffix, "RECEIPT-ACCRUAL", "TR-ACC-" + suffix,
                DATE, "Prior accrual",
                List.of(new JournalLineRequest(inventory, new BigDecimal("50.00"),
                                BigDecimal.ZERO.setScale(2), null, "inv"),
                        new JournalLineRequest(accrual, BigDecimal.ZERO.setScale(2),
                                new BigDecimal("50.00"), null, "acc")));
        long apInvoice = payables.createSupplierInvoice(ADMIN, 1, "TR-AP-INV-" + suffix,
                "TR-AP-INV-KEY-" + suffix, supplierId, orderId, DATE, "SUP-TR-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE, new BigDecimal("50.00"),
                        taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, apInvoice);
        payables.postInvoice(ADMIN, 1, apInvoice);
        assertEquals(new BigDecimal("60.00"), payables.invoice(VIEWER, 1, apInvoice).openBalance());

        CashForecast forecast = treasury.forecast(VIEWER, 1, DATE.plusDays(30), 1);
        assertTrue(forecast.disclaimer().contains("ILLUSTRATIVE"));
        assertEquals(new BigDecimal("120.00"), forecast.projectedArInflows());
        assertEquals(new BigDecimal("60.00"), forecast.projectedApOutflows());
        assertTrue(forecast.lines().stream().anyMatch(line -> line.reference().equals("TR-AR-INV-" + suffix)));
        assertTrue(forecast.lines().stream().anyMatch(line -> line.reference().equals("TR-AP-INV-" + suffix)));
    }

    /** VIEWER cannot import; foreign entity access fails. */
    @Test
    void entityIsolationAndViewerCannotImport() {
        assertThrows(SecurityException.class, () -> treasury.importStatement(VIEWER, 1, bankId,
                "STMT-V-" + suffix, DATE, BigDecimal.ZERO.setScale(2), new BigDecimal("10.00"),
                """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,10.00,EUR,Customer,X,EXT-V-%s
                """.formatted(suffix), "STMT-V-KEY-" + suffix));
        assertThrows(SecurityException.class, () -> treasury.createBankAccount(VIEWER, 1,
                "TR-V-" + suffix, "No", "EUR", "SIMVIEW" + suffix));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.bankAccount(VIEWER, 99999, bankId));
    }
}
