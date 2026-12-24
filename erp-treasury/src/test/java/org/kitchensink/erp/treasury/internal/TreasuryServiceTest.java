// SPDX-License-Identifier: AGPL-3.0-or-later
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
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedPaymentRefund;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedRefundRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.treasury.api.BankChargeStatus;
import org.kitchensink.erp.treasury.api.BankTransfer;
import org.kitchensink.erp.treasury.api.CashForecast;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchStatus;
import org.kitchensink.erp.treasury.api.MatchSuggestion;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.StatementCsvPreview;
import org.kitchensink.erp.treasury.api.StatementLineStatus;
import org.kitchensink.erp.treasury.api.StatementStatus;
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
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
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
    @Autowired private FulfillmentService fulfillment;
    @Autowired private InventoryService inventory;
    @Autowired private PricingService pricing;
    @Autowired private ProcurementService procurement;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private SalesService sales;

    private String suffix;
    private long bankId;
    private long customerId;
    private long supplierId;
    private long skuId;
    private String taxCategory;


    /** Creates bank, customer, supplier, tax and fiscal fixtures. */
    @BeforeEach
    void setUp() {
        ensureProcurementApprover();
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

    private void ensureProcurementApprover() {
        try {
            platform.localActor(APPROVER.id());
        } catch (IllegalArgumentException ex) {
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
        }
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

    /** Duplicate-line rejection leaves statement keys reusable for a corrected CSV. */
    @Test
    void duplicateLineImportCanBeCorrectedAndRetried() {
        String reference = "STMT-RECOVER-" + suffix;
        String sourceKey = "STMT-RECOVER-KEY-" + suffix;
        String duplicateCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,10.00,EUR,Customer,First,EXT-RECOVER-A-%s
                2030-06-14,2030-06-15,5.00,EUR,Customer,Duplicate,EXT-RECOVER-A-%s
                """.formatted(suffix, suffix);
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, 1, bankId,
                reference, DATE, BigDecimal.ZERO, new BigDecimal("15.00"), duplicateCsv, sourceKey));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM treasury_statement "
                + "WHERE entity_id = 1 AND source_key = ?", Integer.class, sourceKey));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM treasury_statement_line "
                + "WHERE entity_id = 1 AND external_id = ?", Integer.class, "EXT-RECOVER-A-" + suffix));

        String correctedCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,10.00,EUR,Customer,First,EXT-RECOVER-A-%s
                2030-06-14,2030-06-15,5.00,EUR,Customer,Second,EXT-RECOVER-B-%s
                """.formatted(suffix, suffix);
        long firstStatementId = treasury.importStatement(ADMIN, 1, bankId, reference, DATE,
                BigDecimal.ZERO, new BigDecimal("15.00"), correctedCsv, sourceKey);
        var firstStatement = treasury.statement(VIEWER, 1, firstStatementId);
        assertEquals(StatementStatus.IMPORTED, firstStatement.status());
        assertEquals(2, firstStatement.lineCount());
        assertEquals(StatementLineStatus.UNMATCHED, firstStatement.lines().getFirst().status());
        assertEquals(new BigDecimal("10.00"), firstStatement.lines().getFirst().amount());
        assertEquals(new BigDecimal("15.00"), firstStatement.closingBalance());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM treasury_statement "
                + "WHERE entity_id = 1 AND source_key = ?", Integer.class, sourceKey));

        String secondReference = "STMT-RECOVER-SECOND-" + suffix;
        String secondSourceKey = "STMT-RECOVER-SECOND-KEY-" + suffix;
        String existingDuplicateCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,2.00,EUR,Customer,New,EXT-RECOVER-C-%s
                2030-06-14,2030-06-15,-1.00,EUR,Bank,Existing,EXT-RECOVER-A-%s
                """.formatted(suffix, suffix);
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, 1, bankId,
                secondReference, DATE, new BigDecimal("15.00"), new BigDecimal("16.00"),
                existingDuplicateCsv, secondSourceKey));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM treasury_statement "
                + "WHERE entity_id = 1 AND source_key = ?", Integer.class, secondSourceKey));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM treasury_statement_line "
                + "WHERE entity_id = 1 AND external_id = ?", Integer.class, "EXT-RECOVER-C-" + suffix));

        String correctedSecondCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,2.00,EUR,Customer,New,EXT-RECOVER-C-%s
                2030-06-14,2030-06-15,-1.00,EUR,Bank,Corrected,EXT-RECOVER-D-%s
                """.formatted(suffix, suffix);
        long secondStatementId = treasury.importStatement(ADMIN, 1, bankId, secondReference, DATE,
                new BigDecimal("15.00"), new BigDecimal("16.00"), correctedSecondCsv, secondSourceKey);
        var secondStatement = treasury.statement(VIEWER, 1, secondStatementId);
        assertEquals(2, secondStatement.lineCount());
        assertEquals(new BigDecimal("16.00"), secondStatement.closingBalance());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM treasury_statement_line "
                + "WHERE entity_id = 1 AND external_id = ?", Integer.class, "EXT-RECOVER-C-" + suffix));
    }

    /** Bank accounts filter by lifecycle and inactive accounts cannot import statements. */
    @Test
    void bankAccountSearchAndLifecycleValidation() {
        assertThrows(IllegalArgumentException.class, () -> treasury.createBankAccount(ADMIN, 1,
                " ", "Invalid account", "EUR", "SIM-INVALID-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> treasury.createBankAccount(ADMIN, 1,
                "TR-" + "X".repeat(40), "Overlong code", "EUR", "SIM-INVALID-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> treasury.createBankAccount(ADMIN, 1,
                "TR-BAD-CURRENCY-" + suffix, "Invalid currency", "EURO", "SIM-CURRENCY-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> treasury.createBankAccount(ADMIN, 1,
                "TR-BAD-CURRENCY-" + suffix, "Invalid currency", null, "SIM-CURRENCY-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> treasury.createBankAccount(ADMIN, 1,
                "TR-BAD-NAME-" + suffix, " ", "EUR", "SIM-NAME-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> treasury.createBankAccount(ADMIN, 1,
                "TR-BAD-IBAN-" + suffix, "Invalid IBAN", "EUR", " "));

        long secondBank = treasury.createBankAccount(ADMIN, 1, "TR-EUR-SECOND-" + suffix,
                "Second treasury account " + suffix, "EUR", "SIM00SECOND" + suffix);
        var all = treasury.searchBankAccounts(VIEWER, 1, "TR-EUR", true, 0, 1);
        assertEquals(1, all.entries().size());
        assertTrue(all.hasNext());
        treasury.setBankAccountActive(ADMIN, 1, secondBank, false);
        assertEquals(1, treasury.searchBankAccounts(VIEWER, 1, "", true, 0, 10).entries().size());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchBankAccounts(VIEWER, 1, "", null, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchBankAccounts(VIEWER, 1, "", null, 0, 101));
        var inactive = treasury.searchBankAccounts(VIEWER, 1, "SECOND", false, 0, 10);
        assertEquals(secondBank, inactive.entries().getFirst().id());
        assertFalse(inactive.hasNext());
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, 1, secondBank,
                "TR-INACTIVE-" + suffix, DATE, BigDecimal.ZERO, BigDecimal.ZERO, "header", "TR-INACTIVE-KEY-" + suffix));
        assertThrows(SecurityException.class,
                () -> treasury.setBankAccountActive(VIEWER, 1, secondBank, true));
        treasury.setBankAccountActive(ADMIN, 1, secondBank, true);
        treasury.setBankAccountActive(ADMIN, 1, secondBank, true);
        assertTrue(treasury.bankAccount(VIEWER, 1, secondBank).active());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.setBankAccountActive(ADMIN, 1, Long.MAX_VALUE, true));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.bankAccount(VIEWER, 1, Long.MAX_VALUE));
    }

    /** Strict import rejects malformed rows, headers and normalized monetary input. */
    @Test
    void importStatementRejectsMalformedCsvRowsAndHeaders() {
        String header = "bookingDate,valueDate,amount,currency,counterparty,reference,externalId";
        String validRow = "\n2030-06-14,2030-06-15,10.00,EUR,Customer,Receipt,EXT-VALID-" + suffix;
        String reference = "TR-INVALID-" + suffix;
        String sourceKey = "TR-INVALID-KEY-" + suffix;
        assertImportRejected(bankId, " ", DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + validRow, sourceKey);
        assertImportRejected(bankId, reference, null, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + validRow, sourceKey);
        assertImportRejected(bankId, reference, DATE, new BigDecimal("0.001"),
                new BigDecimal("10.00"), header + validRow, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO, null,
                header + validRow, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), null, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), "  ", sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), "wrong,header\nrow", sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + "\n2030-06-14,2030-06-15,10.00,EUR,Customer,Receipt",
                sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + "\nnot-a-date,2030-06-15,10.00,EUR,Customer,Receipt,EXT-DATE-"
                        + suffix, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + "\n2030-06-14,2030-06-15,one,EUR,Customer,Receipt,EXT-AMOUNT-"
                        + suffix, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + "\n2030-06-14,2030-06-15,10.00,EURO,Customer,Receipt,EXT-CURRENCY-"
                        + suffix, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + "\n2030-06-14,2030-06-15,10.00,USD,Customer,Receipt,EXT-USD-"
                        + suffix, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + "\n2030-06-14,2030-06-15,10.00,EUR, ,Receipt,EXT-CP-"
                        + suffix, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + "\n2030-06-14,2030-06-15,10.00,EUR,Customer, ,EXT-REF-"
                        + suffix, sourceKey);
        assertImportRejected(bankId, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + "\n2030-06-14,2030-06-15,10.00,EUR,Customer,Receipt, ",
                sourceKey);
        assertImportRejected(Long.MAX_VALUE, reference, DATE, BigDecimal.ZERO,
                new BigDecimal("10.00"), header + validRow, sourceKey);
    }

    /** Exact match, many-to-one partial lines, and unmatch reopen. */
    @Test
    void matchExactManyToOneAndUnmatch() {
        long arPay = receivables.recordPayment(ADMIN, 1, "TR-AR-PAY-" + suffix,
                "TR-AR-PAY-KEY-" + suffix, customerId, new BigDecimal("100.00"), "EUR", DATE);
        long secondaryArPay = receivables.recordPayment(ADMIN, 1, "TR-AR-PAY-SECONDARY-" + suffix,
                "TR-AR-PAY-SECONDARY-KEY-" + suffix, customerId, new BigDecimal("5.00"), "EUR", DATE);
        long apPay = payables.recordPayment(ADMIN, 1, "TR-AP-PAY-" + suffix,
                "TR-AP-PAY-KEY-" + suffix, supplierId, new BigDecimal("60.00"), "EUR", DATE);
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,100.00,EUR,Customer,TR-AR-PAY-%s,EXT-IN-%s
                2030-06-14,2030-06-15,-25.00,EUR,Supplier,TR-AP-PAY-%s,EXT-OUT1-%s
                2030-06-14,2030-06-15,-35.00,EUR,Supplier,TR-AP-PAY-%s,EXT-OUT2-%s
                """.formatted(suffix, suffix, suffix, suffix, suffix, suffix);
        long statementId = treasury.importStatement(ADMIN, 1, bankId, "STMT-M-" + suffix, DATE,
                new BigDecimal("500.00"), new BigDecimal("540.00"), csv, "STMT-M-KEY-" + suffix);
        var statement = treasury.statement(VIEWER, 1, statementId);
        long inflow = statement.lines().get(0).id();
        long out1 = statement.lines().get(1).id();
        long out2 = statement.lines().get(2).id();
        long nearArStatement = importSingleLine("Unrelated AR line", DATE,
                new BigDecimal("10.00"), "EUR", "NEAR-AR");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, nearArStatement).lines().getFirst().id()).isEmpty());
        long exactStatement = importSingleLine("Unrelated", DATE, new BigDecimal("100.00"), "EUR", "EXACT");
        var exactSuggestion = treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, exactStatement).lines().getFirst().id());
        assertTrue(exactSuggestion.stream().anyMatch(suggestion ->
                suggestion.type() == MatchTargetType.RECEIVABLE_PAYMENT
                        && suggestion.reason().equals("Exact amount within ±3 days")));
        long lateArStatement = importSingleLine("TR-AR-PAY-" + suffix, DATE.plusDays(10),
                new BigDecimal("50.00"), "EUR", "LATE-AR");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, lateArStatement).lines().getFirst().id()).stream()
                .anyMatch(suggestion -> suggestion.type() == MatchTargetType.RECEIVABLE_PAYMENT
                        && suggestion.reason().equals("Reference text contains")));
        long lateApStatement = importSingleLine("TR-AP-PAY-" + suffix, DATE.plusDays(10),
                new BigDecimal("-30.00"), "EUR", "LATE-AP");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, lateApStatement).lines().getFirst().id()).stream()
                .anyMatch(suggestion -> suggestion.type() == MatchTargetType.PAYABLE_PAYMENT
                        && suggestion.reason().equals("Reference text contains")));
        long nearApStatement = importSingleLine("Unrelated AP line", DATE,
                new BigDecimal("-10.00"), "EUR", "NEAR-AP");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, nearApStatement).lines().getFirst().id()).isEmpty());
        long exactApStatement = importSingleLine("Unrelated AP line", DATE,
                new BigDecimal("-60.00"), "EUR", "EXACT-AP");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, exactApStatement).lines().getFirst().id()).stream()
                .anyMatch(suggestion -> suggestion.type() == MatchTargetType.PAYABLE_PAYMENT
                        && suggestion.reason().equals("Exact amount within ±3 days")));
        long gbpBank = treasury.createBankAccount(ADMIN, 1, "TR-GBP-" + suffix,
                "Treasury GBP " + suffix, "GBP", "SIM00GBP" + suffix);
        String gbpCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-15,2030-06-15,10.00,GBP,Customer,Foreign,EXT-GBP-%s
                """.formatted(suffix);
        long gbpStatement = treasury.importStatement(ADMIN, 1, gbpBank, "STMT-GBP-" + suffix,
                DATE, BigDecimal.ZERO, new BigDecimal("10.00"), gbpCsv, "STMT-GBP-KEY-" + suffix);
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, gbpStatement).lines().getFirst().id()).isEmpty());
        String lateCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-25,2030-06-25,50.00,EUR,Customer,Unrelated,EXT-LATE-%s
                """.formatted(suffix);
        long lateStatement = treasury.importStatement(ADMIN, 1, bankId, "STMT-LATE-" + suffix,
                DATE.plusDays(10), BigDecimal.ZERO, new BigDecimal("50.00"), lateCsv,
                "STMT-LATE-KEY-" + suffix);
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, lateStatement).lines().getFirst().id()).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchLines(ADMIN, 1, inflow, null));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchLines(ADMIN, 1, inflow, List.of()));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                java.util.Arrays.asList((MatchTarget) null)));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(null, arPay, new BigDecimal("100.00")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, arPay, BigDecimal.ZERO))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, arPay, new BigDecimal("101.00")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay, new BigDecimal("100.00")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, arPay, new BigDecimal("50.00")),
                        new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, arPay, new BigDecimal("50.00")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, Long.MAX_VALUE,
                        new BigDecimal("100.00")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, Long.MAX_VALUE,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, arPay, new BigDecimal("100.00")))));
        assertTrue(treasury.suggestMatches(VIEWER, 1, out1).stream().anyMatch(suggestion ->
                suggestion.type() == MatchTargetType.PAYABLE_PAYMENT && suggestion.id() == apPay));
        var suggestions = treasury.suggestMatches(VIEWER, 1, inflow);
        assertTrue(suggestions.stream().anyMatch(s -> s.type() == MatchTargetType.RECEIVABLE_PAYMENT
                && s.id() == arPay));
        treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, arPay,
                        new BigDecimal("100.00"))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, arPay, BigDecimal.ONE))));
        assertEquals(StatementLineStatus.MATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().get(0).status());
        assertTrue(treasury.suggestMatches(VIEWER, 1, inflow).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, inflow,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, secondaryArPay, BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, 1,
                List.of(inflow), new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT,
                        secondaryArPay, new BigDecimal("5.00"))));
        long noReceivableSuggestion = importSingleLine("Unrelated AR line", DATE,
                new BigDecimal("10.00"), "EUR", "CLOSED-AR");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, noReceivableSuggestion).lines().getFirst().id()).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchManyToOne(ADMIN, 1, null,
                        new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay, new BigDecimal("60.00"))));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchManyToOne(ADMIN, 1, List.of(),
                        new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay, new BigDecimal("60.00"))));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchManyToOne(ADMIN, 1, List.of(out1, out2), null));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, 1,
                List.of(out1, out2), new MatchTarget(null, apPay, new BigDecimal("60.00"))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, 1,
                List.of(out1), new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay,
                        new BigDecimal("60.00"))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, 1,
                List.of(out1, out2), new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay,
                        new BigDecimal("59.00"))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, 1,
                List.of(out1, out1), new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay,
                        new BigDecimal("60.00"))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, 1,
                java.util.Arrays.asList(out1, null), new MatchTarget(MatchTargetType.PAYABLE_PAYMENT,
                        apPay, new BigDecimal("60.00"))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, 1,
                List.of(inflow), new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay,
                        new BigDecimal("60.00"))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, 1,
                List.of(Long.MAX_VALUE), new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay,
                        new BigDecimal("60.00"))));
        treasury.matchManyToOne(ADMIN, 1, List.of(out1, out2),
                new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, apPay, new BigDecimal("60.00")));
        statement = treasury.statement(VIEWER, 1, statementId);
        assertEquals(StatementLineStatus.MATCHED, statement.lines().get(1).status());
        assertEquals(StatementLineStatus.MATCHED, statement.lines().get(2).status());
        long noPayableSuggestion = importSingleLine("Unrelated AP line", DATE,
                new BigDecimal("-1.00"), "EUR", "CLOSED-AP");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, noPayableSuggestion).lines().getFirst().id()).isEmpty());
        long groupId = jdbc.queryForObject(
                "SELECT match_group_id FROM treasury_match_link WHERE entity_id = 1 "
                        + "AND statement_line_id = ? AND target_type = 'RECEIVABLE_PAYMENT'",
                Long.class, inflow);
        assertThrows(IllegalArgumentException.class,
                () -> treasury.unmatch(ADMIN, 1, groupId, " "));
        assertThrows(SecurityException.class,
                () -> treasury.unmatch(VIEWER, 1, groupId, "Viewer denied"));
        treasury.unmatch(ADMIN, 1, groupId, "Operator correction");
        assertThrows(IllegalArgumentException.class,
                () -> treasury.unmatch(ADMIN, 1, groupId, "Already reversed"));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.unmatch(ADMIN, 1, Long.MAX_VALUE, "Unknown match group"));
        assertEquals(StatementLineStatus.UNMATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().get(0).status());
        assertEquals(new BigDecimal("0.00"),
                treasury.statement(VIEWER, 1, statementId).lines().get(0).matchedAmount());
    }

    /** Partial groups compose to a full match and each unmatch restores its own remainder. */
    @Test
    void partialMatchGroupsAndUnmatchReopenRemainders() {
        long paymentId = receivables.recordPayment(ADMIN, 1, "TR-PARTIAL-AR-" + suffix,
                "TR-PARTIAL-AR-KEY-" + suffix, customerId, new BigDecimal("100.00"), "EUR", DATE);
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-15,2030-06-15,60.00,EUR,Customer,TR-PARTIAL-AR-%s,EXT-PARTIAL-AR-%s
                """.formatted(suffix, suffix);
        long statementId = treasury.importStatement(ADMIN, 1, bankId, "TR-PARTIAL-STMT-" + suffix,
                DATE, new BigDecimal("1000.00"), new BigDecimal("1060.00"), csv,
                "TR-PARTIAL-STMT-KEY-" + suffix);
        long lineId = treasury.statement(VIEWER, 1, statementId).lines().getFirst().id();
        var target = new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, paymentId,
                new BigDecimal("30.00"));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, lineId,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, paymentId,
                        new BigDecimal("61.00")))));
        treasury.matchLines(ADMIN, 1, lineId, List.of(target));
        assertEquals(StatementLineStatus.PARTIALLY_MATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().getFirst().status());
        treasury.matchLines(ADMIN, 1, lineId, List.of(target));
        assertEquals(StatementLineStatus.MATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().getFirst().status());

        List<Long> groups = jdbc.query("SELECT DISTINCT match_group_id FROM treasury_match_link "
                        + "WHERE entity_id = 1 AND statement_line_id = ? ORDER BY match_group_id",
                (rs, row) -> rs.getLong(1), lineId);
        assertEquals(2, groups.size());
        treasury.unmatch(ADMIN, 1, groups.getFirst(), "Partial match correction");
        assertEquals(StatementLineStatus.PARTIALLY_MATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().getFirst().status());
        assertEquals(new BigDecimal("30.00"), treasury.statement(VIEWER, 1, statementId)
                .lines().getFirst().matchedAmount());
        treasury.unmatch(ADMIN, 1, groups.getLast(), "Reopen remaining statement amount");
        assertEquals(StatementLineStatus.UNMATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().getFirst().status());
        assertEquals(new BigDecimal("0.00"), treasury.statement(VIEWER, 1, statementId)
                .lines().getFirst().matchedAmount());
    }

    /** Reconciliation reports signed book balances, unmatched statement lines and AP/AR items. */
    @Test
    void reconciliationReportIncludesUnmatchedBookAndStatementItems() {
        receivables.recordPayment(ADMIN, 1, "TR-RECON-AR-" + suffix,
                "TR-RECON-AR-KEY-" + suffix, customerId, new BigDecimal("100.00"), "EUR", DATE);
        long matchedArPayment = receivables.recordPayment(ADMIN, 1, "TR-RECON-AR-MATCH-" + suffix,
                "TR-RECON-AR-MATCH-KEY-" + suffix, customerId, new BigDecimal("5.00"), "EUR", DATE);
        receivables.recordPayment(ADMIN, 1, "TR-RECON-AR-FUTURE-" + suffix,
                "TR-RECON-AR-FUTURE-KEY-" + suffix, customerId, new BigDecimal("5.00"), "EUR",
                DATE.plusDays(1));
        payables.recordPayment(ADMIN, 1, "TR-RECON-AP-" + suffix,
                "TR-RECON-AP-KEY-" + suffix, supplierId, new BigDecimal("60.00"), "EUR", DATE);
        payables.recordPayment(ADMIN, 1, "TR-RECON-AP-FUTURE-" + suffix,
                "TR-RECON-AP-FUTURE-KEY-" + suffix, supplierId, new BigDecimal("5.00"), "EUR",
                DATE.plusDays(1));
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,10.00,EUR,Customer,UNMATCHED,EXT-RECON-%s
                2030-06-14,2030-06-15,5.00,EUR,Customer,Matched,EXT-RECON-MATCH-%s
                2030-06-16,2030-06-16,5.00,EUR,Customer,Future,EXT-RECON-FUTURE-%s
                """.formatted(suffix, suffix, suffix);
        long statementId = treasury.importStatement(ADMIN, 1, bankId, "TR-RECON-STMT-" + suffix,
                DATE, new BigDecimal("1000.00"), new BigDecimal("1020.00"), csv,
                "TR-RECON-STMT-KEY-" + suffix);
        long matchedLineId = treasury.statement(VIEWER, 1, statementId).lines().get(1).id();
        treasury.matchLines(ADMIN, 1, matchedLineId, List.of(new MatchTarget(
                MatchTargetType.RECEIVABLE_PAYMENT, matchedArPayment, new BigDecimal("5.00"))));

        var report = treasury.reconcileReport(VIEWER, 1, bankId, DATE);
        assertEquals(new BigDecimal("1020.00"), report.statementBalance());
        assertEquals(new BigDecimal("45.00"), report.bookBalance());
        assertEquals(new BigDecimal("975.00"), report.difference());
        assertEquals(1, report.unmatchedStatementLines().size());
        assertEquals(2, report.unmatchedBookItems().size());
        assertTrue(report.unmatchedBookItems().stream()
                .anyMatch(item -> item.type() == MatchTargetType.RECEIVABLE_PAYMENT));
        assertTrue(report.unmatchedBookItems().stream()
                .anyMatch(item -> item.type() == MatchTargetType.PAYABLE_PAYMENT));
        assertEquals(1, treasury.searchStatements(VIEWER, 1, bankId,
                "TR-RECON-STMT-" + suffix, 0, 10).entries().size());
        assertEquals(1, treasury.searchStatements(VIEWER, 1, null, "", 0, 10).entries().size());
        String oldCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-14,1.00,EUR,Customer,Old,EXT-RECON-OLD-%s
                """.formatted(suffix);
        treasury.importStatement(ADMIN, 1, bankId, "TR-RECON-OLD-" + suffix, DATE.minusDays(1),
                BigDecimal.ZERO, BigDecimal.ONE, oldCsv, "TR-RECON-OLD-KEY-" + suffix);
        var statementPage = treasury.searchStatements(VIEWER, 1, bankId, "", 0, 1);
        assertEquals(1, statementPage.entries().size());
        assertTrue(statementPage.hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.reconcileReport(VIEWER, 1, bankId, null));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchStatements(VIEWER, 1, bankId, "", -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchStatements(VIEWER, 1, bankId, "", 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchStatements(VIEWER, 1, bankId, "", 0, 101));
        assertTrue(treasury.searchStatements(VIEWER, 1, bankId, "", 1001, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.statement(VIEWER, 1, Long.MAX_VALUE));
        assertEquals(statementId, treasury.statement(VIEWER, 1, statementId).id());
    }

    /** Reconciliation lists date-bounded open transfers and charges after partial statement matches. */
    @Test
    void reconciliationIncludesOpenTreasuryTargetsWithPartialMatchAndCutoff() {
        long peerBankId = treasury.createBankAccount(ADMIN, 1, "TR-RECON-PEER-" + suffix,
                "Treasury reconciliation peer " + suffix, "EUR", "SIM-RECON-PEER-" + suffix);
        long transferOutId = treasury.createTransfer(ADMIN, 1, "TR-RECON-OUT-" + suffix,
                "TR-RECON-OUT-KEY-" + suffix, bankId, peerBankId,
                new BigDecimal("10.00"), new BigDecimal("10.00"),
                new BigDecimal("10.00"), new BigDecimal("10.00"), DATE);
        assertEquals(transferOutId, treasury.createTransfer(ADMIN, 1, "TR-RECON-OUT-" + suffix,
                "TR-RECON-OUT-KEY-" + suffix, bankId, peerBankId,
                new BigDecimal("10.00"), new BigDecimal("10.00"),
                new BigDecimal("10.00"), new BigDecimal("10.00"), DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                "TR-RECON-OUT-" + suffix, "TR-RECON-OUT-KEY-" + suffix, bankId, peerBankId,
                new BigDecimal("11.00"), new BigDecimal("11.00"),
                new BigDecimal("11.00"), new BigDecimal("11.00"), DATE));
        long transferInId = treasury.createTransfer(ADMIN, 1, "TR-RECON-IN-" + suffix,
                "TR-RECON-IN-KEY-" + suffix, peerBankId, bankId,
                new BigDecimal("20.00"), new BigDecimal("20.00"),
                new BigDecimal("20.00"), new BigDecimal("20.00"), DATE);
        treasury.createTransfer(ADMIN, 1, "TR-RECON-FUTURE-" + suffix,
                "TR-RECON-FUTURE-KEY-" + suffix, bankId, peerBankId,
                new BigDecimal("3.00"), new BigDecimal("3.00"),
                new BigDecimal("3.00"), new BigDecimal("3.00"), DATE.plusDays(1));
        long chargeId = treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-RECON-CHARGE-" + suffix, "TR-RECON-CHARGE-KEY-" + suffix,
                new BigDecimal("5.00"), DATE);
        assertEquals(chargeId, treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-RECON-CHARGE-" + suffix, "TR-RECON-CHARGE-KEY-" + suffix,
                new BigDecimal("5.00"), DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-RECON-CHARGE-" + suffix, "TR-RECON-CHARGE-KEY-" + suffix,
                new BigDecimal("6.00"), DATE));

        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-15,2030-06-15,4.00,EUR,Counterparty,Transfer-in,EXT-RECON-IN-%s
                2030-06-15,2030-06-15,-3.00,EUR,Counterparty,Transfer-out,EXT-RECON-OUT-%s
                2030-06-15,2030-06-15,-2.00,EUR,Counterparty,Bank-charge,EXT-RECON-CHARGE-%s
                """.formatted(suffix, suffix, suffix);
        long statementId = treasury.importStatement(ADMIN, 1, bankId, "TR-RECON-TREASURY-" + suffix,
                DATE, new BigDecimal("1000.00"), new BigDecimal("999.00"), csv,
                "TR-RECON-TREASURY-KEY-" + suffix);
        var statement = treasury.statement(VIEWER, 1, statementId);
        var lines = statement.lines();

        assertThrows(SecurityException.class, () -> treasury.matchLines(VIEWER, 1, lines.getFirst().id(),
                List.of(new MatchTarget(MatchTargetType.TRANSFER_IN, transferInId,
                        new BigDecimal("4.00")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1,
                lines.getFirst().id(), List.of(new MatchTarget(MatchTargetType.TRANSFER_IN, Long.MAX_VALUE,
                        new BigDecimal("4.00")))));

        var beforeMatch = treasury.reconcileReport(VIEWER, 1, bankId, DATE);
        assertEquals(3, beforeMatch.unmatchedStatementLines().size());
        assertEquals(3, beforeMatch.unmatchedBookItems().size());
        assertEquals(new BigDecimal("10.00"), beforeMatch.unmatchedBookItems().stream()
                .filter(item -> item.type() == MatchTargetType.TRANSFER_OUT && item.id() == transferOutId)
                .findFirst().orElseThrow().amount());
        assertEquals(new BigDecimal("20.00"), beforeMatch.unmatchedBookItems().stream()
                .filter(item -> item.type() == MatchTargetType.TRANSFER_IN && item.id() == transferInId)
                .findFirst().orElseThrow().amount());
        assertEquals(new BigDecimal("5.00"), beforeMatch.unmatchedBookItems().stream()
                .filter(item -> item.type() == MatchTargetType.BANK_CHARGE && item.id() == chargeId)
                .findFirst().orElseThrow().amount());
        var beforeDate = treasury.reconcileReport(VIEWER, 1, bankId, DATE.minusDays(1));
        assertEquals(BigDecimal.ZERO.setScale(2), beforeDate.statementBalance());
        assertEquals(BigDecimal.ZERO.setScale(2), beforeDate.bookBalance());
        assertTrue(beforeDate.unmatchedBookItems().isEmpty());
        assertTrue(beforeDate.unmatchedStatementLines().isEmpty());

        treasury.matchLines(ADMIN, 1, lines.get(0).id(), List.of(new MatchTarget(
                MatchTargetType.TRANSFER_IN, transferInId, new BigDecimal("4.00"))));
        treasury.matchLines(ADMIN, 1, lines.get(1).id(), List.of(new MatchTarget(
                MatchTargetType.TRANSFER_OUT, transferOutId, new BigDecimal("3.00"))));
        treasury.matchLines(ADMIN, 1, lines.get(2).id(), List.of(new MatchTarget(
                MatchTargetType.BANK_CHARGE, chargeId, new BigDecimal("2.00"))));

        var report = treasury.reconcileReport(VIEWER, 1, bankId, DATE);
        assertEquals(new BigDecimal("999.00"), report.statementBalance());
        assertEquals(new BigDecimal("-5.00"), report.bookBalance());
        assertEquals(new BigDecimal("1004.00"), report.difference());
        assertTrue(report.unmatchedStatementLines().isEmpty());
        assertEquals(3, report.unmatchedBookItems().size());
        assertEquals(new BigDecimal("7.00"), report.unmatchedBookItems().stream()
                .filter(item -> item.type() == MatchTargetType.TRANSFER_OUT && item.id() == transferOutId)
                .findFirst().orElseThrow().amount());
        assertEquals(new BigDecimal("16.00"), report.unmatchedBookItems().stream()
                .filter(item -> item.type() == MatchTargetType.TRANSFER_IN && item.id() == transferInId)
                .findFirst().orElseThrow().amount());
        assertEquals(new BigDecimal("3.00"), report.unmatchedBookItems().stream()
                .filter(item -> item.type() == MatchTargetType.BANK_CHARGE && item.id() == chargeId)
                .findFirst().orElseThrow().amount());
        assertTrue(treasury.statement(VIEWER, 1, statementId).lines().stream()
                .allMatch(line -> line.status() == StatementLineStatus.MATCHED));
    }

    /** Open transfers from another legal entity never appear in this bank's report. */
    @Test
    void reconciliationTreasuryTargetsAreEntityScoped() {
        String entityCode = "TR-RECON-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Treasury reconciliation entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, entityCode);
        platform.createFiscalPeriod(ADMIN, otherEntityId, "FY30-RECON-" + suffix,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long cashAccountId = accounting.createAccount(ADMIN, otherEntityId, "1000", "Cash",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, otherEntityId, AccountRole.CASH, cashAccountId);
        long otherBankId = treasury.createBankAccount(ADMIN, otherEntityId, "TR-ENTITY-A-" + suffix,
                "Treasury entity bank " + suffix, "EUR", "SIM-ENTITY-A-" + suffix);
        long otherPeerId = treasury.createBankAccount(ADMIN, otherEntityId, "TR-ENTITY-B-" + suffix,
                "Treasury entity peer " + suffix, "EUR", "SIM-ENTITY-B-" + suffix);
        String reference = "TR-RECON-SHARED-" + suffix;
        String sourceKey = "TR-RECON-SHARED-KEY-" + suffix;
        long firstTransferId = treasury.createTransfer(ADMIN, 1, reference, sourceKey,
                bankId, treasury.createBankAccount(ADMIN, 1, "TR-ENTITY-PEER-" + suffix,
                        "Treasury primary peer " + suffix, "EUR", "SIM-ENTITY-PRIMARY-" + suffix),
                new BigDecimal("8.00"), new BigDecimal("8.00"),
                new BigDecimal("8.00"), new BigDecimal("8.00"), DATE);
        long secondTransferId = treasury.createTransfer(ADMIN, otherEntityId, reference, sourceKey,
                otherBankId, otherPeerId, new BigDecimal("12.00"), new BigDecimal("12.00"),
                new BigDecimal("12.00"), new BigDecimal("12.00"), DATE);

        var firstReport = treasury.reconcileReport(VIEWER, 1, bankId, DATE);
        var secondReport = treasury.reconcileReport(VIEWER, otherEntityId, otherBankId, DATE);
        assertEquals(1, firstReport.unmatchedBookItems().size());
        assertEquals(firstTransferId, firstReport.unmatchedBookItems().getFirst().id());
        assertEquals(new BigDecimal("8.00"), firstReport.unmatchedBookItems().getFirst().amount());
        assertEquals(1, secondReport.unmatchedBookItems().size());
        assertEquals(secondTransferId, secondReport.unmatchedBookItems().getFirst().id());
        assertEquals(new BigDecimal("12.00"), secondReport.unmatchedBookItems().getFirst().amount());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.reconcileReport(VIEWER, 1, otherBankId, DATE));
    }

    /** Bank charges post once and reconcile from a signed statement outflow. */
    @Test
    void bankChargesPostMatchAndSearch() {
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-CHARGE-INVALID-" + suffix, "TR-CHARGE-INVALID-KEY-" + suffix, BigDecimal.ZERO, DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-CHARGE-INVALID-" + suffix, "TR-CHARGE-INVALID-KEY-" + suffix,
                new BigDecimal("-1.00"), DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-CHARGE-INVALID-" + suffix, "TR-CHARGE-INVALID-KEY-" + suffix, null, DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-CHARGE-INVALID-" + suffix, "TR-CHARGE-INVALID-KEY-" + suffix,
                new BigDecimal("1.001"), DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-CHARGE-INVALID-" + suffix, "TR-CHARGE-INVALID-KEY-" + suffix,
                BigDecimal.ONE, null));
        assertThrows(SecurityException.class, () -> treasury.recordBankCharge(VIEWER, 1, bankId,
                "TR-CHARGE-INVALID-" + suffix, "TR-CHARGE-INVALID-KEY-" + suffix,
                BigDecimal.ONE, DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, Long.MAX_VALUE,
                "TR-CHARGE-MISSING-" + suffix, "TR-CHARGE-MISSING-KEY-" + suffix,
                BigDecimal.ONE, DATE));

        long chargeId = treasury.recordBankCharge(ADMIN, 1, bankId, "TR-CHARGE-" + suffix,
                "TR-CHARGE-KEY-" + suffix, new BigDecimal("10.00"), DATE);
        assertEquals(chargeId, treasury.recordBankCharge(ADMIN, 1, bankId, "TR-CHARGE-" + suffix,
                "TR-CHARGE-KEY-" + suffix, new BigDecimal("10.00"), DATE));
        jdbc.update("UPDATE treasury_bank_charge SET payload_hash = NULL WHERE entity_id = 1 AND id = ?",
                chargeId);
        assertEquals(chargeId, treasury.recordBankCharge(ADMIN, 1, bankId, "TR-CHARGE-" + suffix,
                "TR-CHARGE-KEY-" + suffix, new BigDecimal("10.00"), DATE));
        assertEquals(64, jdbc.queryForObject("SELECT payload_hash FROM treasury_bank_charge "
                + "WHERE entity_id = 1 AND id = ?", String.class, chargeId).length());
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-CHARGE-" + suffix, "TR-CHARGE-KEY-" + suffix, new BigDecimal("11.00"), DATE));
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,-10.00,EUR,Bank,Unrelated charge,EXT-CHARGE-%s
                """.formatted(suffix);
        long statementId = treasury.importStatement(ADMIN, 1, bankId, "TR-CHARGE-STMT-" + suffix,
                DATE, new BigDecimal("100.00"), new BigDecimal("90.00"), csv,
                "TR-CHARGE-STMT-KEY-" + suffix);
        long lineId = treasury.statement(VIEWER, 1, statementId).lines().getFirst().id();
        assertTrue(treasury.suggestMatches(VIEWER, 1, lineId).stream().anyMatch(suggestion ->
                suggestion.type() == MatchTargetType.BANK_CHARGE && suggestion.id() == chargeId));
        treasury.matchLines(ADMIN, 1, lineId, List.of(new MatchTarget(
                MatchTargetType.BANK_CHARGE, chargeId, new BigDecimal("10.00"))));
        var matched = treasury.bankCharge(VIEWER, 1, chargeId);
        assertEquals(BankChargeStatus.MATCHED, matched.status());
        assertEquals(new BigDecimal("10.00"), matched.matchedAmount());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.bankCharge(VIEWER, 1, Long.MAX_VALUE));

        treasury.setBankAccountActive(ADMIN, 1, bankId, false);
        assertThrows(IllegalArgumentException.class, () -> treasury.recordBankCharge(ADMIN, 1, bankId,
                "TR-CHARGE-INACTIVE-" + suffix, "TR-CHARGE-INACTIVE-KEY-" + suffix,
                BigDecimal.ONE, DATE));
        treasury.setBankAccountActive(ADMIN, 1, bankId, true);
        treasury.recordBankCharge(ADMIN, 1, bankId, "TR-CHARGE-SECOND-" + suffix,
                "TR-CHARGE-SECOND-KEY-" + suffix, new BigDecimal("5.00"), DATE);
        var page = treasury.searchBankCharges(VIEWER, 1, "TR-CHARGE-", 0, 1);
        assertEquals(1, page.entries().size());
        assertTrue(page.hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchBankCharges(VIEWER, 1, "", -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchBankCharges(VIEWER, 1, "", 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchBankCharges(VIEWER, 1, "", 0, 101));
        assertTrue(treasury.searchBankCharges(VIEWER, 1, "", 1001, 10).entries().isEmpty());
    }

    /** Payment batches validate unique AP payment IDs, preserve retries and support paging. */
    @Test
    void paymentBatchValidatesIdsAndSearches() {
        long firstPayment = payables.recordPayment(ADMIN, 1, "TR-BATCH-PAY-1-" + suffix,
                "TR-BATCH-PAY-KEY-1-" + suffix, supplierId, new BigDecimal("10.00"), "EUR", DATE);
        long secondPayment = payables.recordPayment(ADMIN, 1, "TR-BATCH-PAY-2-" + suffix,
                "TR-BATCH-PAY-KEY-2-" + suffix, supplierId, new BigDecimal("20.00"), "EUR", DATE);
        long thirdPayment = payables.recordPayment(ADMIN, 1, "TR-BATCH-PAY-3-" + suffix,
                "TR-BATCH-PAY-KEY-3-" + suffix, supplierId, new BigDecimal("30.00"), "EUR", DATE);
        assertThrows(IllegalArgumentException.class, () -> treasury.createPaymentBatch(ADMIN, 1,
                "TR-BATCH-INVALID-" + suffix, "TR-BATCH-INVALID-KEY-" + suffix, null));
        assertThrows(IllegalArgumentException.class, () -> treasury.createPaymentBatch(ADMIN, 1,
                "TR-BATCH-INVALID-" + suffix, "TR-BATCH-INVALID-KEY-" + suffix, List.of()));
        assertThrows(IllegalArgumentException.class, () -> treasury.createPaymentBatch(ADMIN, 1,
                "TR-BATCH-INVALID-" + suffix, "TR-BATCH-INVALID-KEY-" + suffix,
                java.util.Collections.nCopies(51, firstPayment)));
        assertThrows(IllegalArgumentException.class, () -> treasury.createPaymentBatch(ADMIN, 1,
                "TR-BATCH-INVALID-" + suffix, "TR-BATCH-INVALID-KEY-" + suffix,
                List.of(firstPayment, firstPayment)));
        assertThrows(IllegalArgumentException.class, () -> treasury.createPaymentBatch(ADMIN, 1,
                "TR-BATCH-INVALID-" + suffix, "TR-BATCH-INVALID-KEY-" + suffix,
                List.of(Long.MAX_VALUE)));
        assertThrows(IllegalArgumentException.class, () -> treasury.createPaymentBatch(ADMIN, 1,
                "TR-BATCH-INVALID-" + suffix, "TR-BATCH-INVALID-KEY-" + suffix,
                java.util.Arrays.asList((Long) null)));

        String reference = "TR-BATCH-" + suffix;
        String sourceKey = "TR-BATCH-KEY-" + suffix;
        long batchId = treasury.createPaymentBatch(ADMIN, 1, reference, sourceKey,
                List.of(firstPayment, secondPayment));
        assertEquals(batchId, treasury.createPaymentBatch(ADMIN, 1, reference, sourceKey,
                List.of(firstPayment, secondPayment)));
        jdbc.update("UPDATE treasury_payment_batch SET payload_hash = NULL WHERE entity_id = 1 AND id = ?",
                batchId);
        assertEquals(batchId, treasury.createPaymentBatch(ADMIN, 1, reference, sourceKey,
                List.of(secondPayment, firstPayment)));
        assertEquals(64, jdbc.queryForObject("SELECT payload_hash FROM treasury_payment_batch "
                + "WHERE entity_id = 1 AND id = ?", String.class, batchId).length());
        assertThrows(IllegalArgumentException.class, () -> treasury.createPaymentBatch(ADMIN, 1,
                reference, sourceKey, List.of(firstPayment)));
        assertEquals(2, treasury.paymentBatch(VIEWER, 1, batchId).payablePaymentIds().size());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.paymentBatch(VIEWER, 1, Long.MAX_VALUE));
        long secondBatch = treasury.createPaymentBatch(ADMIN, 1, "TR-BATCH-SECOND-" + suffix,
                "TR-BATCH-SECOND-KEY-" + suffix, List.of(thirdPayment));
        assertTrue(secondBatch > batchId);
        var page = treasury.searchPaymentBatches(VIEWER, 1, "TR-BATCH", 0, 1);
        assertEquals(1, page.entries().size());
        assertTrue(page.hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchPaymentBatches(VIEWER, 1, "", 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchPaymentBatches(VIEWER, 1, "", 0, 101));
        assertTrue(treasury.searchPaymentBatches(VIEWER, 1, "", 1001, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.searchPaymentBatches(VIEWER, 1, "", -1, 10));
    }

    /** FX transfer posts difference and moves book balances. */
    @Test
    void fxTransferCreatesBalancedLegsAndDifference() {
        long usdBank = treasury.createBankAccount(ADMIN, 1, "TR-USD-" + suffix,
                "Treasury USD " + suffix, "USD", "SIM00USD" + suffix + "0000000001");
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                "TR-INVALID-" + suffix, "TR-INVALID-KEY-" + suffix, bankId, bankId,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                "TR-INVALID-" + suffix, "TR-INVALID-KEY-" + suffix, bankId, usdBank,
                BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                "TR-INVALID-" + suffix, "TR-INVALID-KEY-" + suffix, bankId, usdBank,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, null));
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                " ", "TR-INVALID-KEY-" + suffix, bankId, usdBank,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, DATE));
        // Seed EUR book so transfer can leave the account.
        jdbc.update("UPDATE treasury_bank_account SET book_balance = 500.00 WHERE entity_id = 1 AND id = ?",
                bankId);
        long transferId = treasury.createTransfer(ADMIN, 1, "TR-FX-" + suffix, "TR-FX-KEY-" + suffix,
                bankId, usdBank, new BigDecimal("100.00"), new BigDecimal("110.00"),
                new BigDecimal("100.00"), new BigDecimal("95.00"), DATE);
        assertEquals(transferId, treasury.createTransfer(ADMIN, 1, "TR-FX-" + suffix,
                "TR-FX-KEY-" + suffix, bankId, usdBank, new BigDecimal("100.00"), new BigDecimal("110.00"),
                new BigDecimal("100.00"), new BigDecimal("95.00"), DATE));
        jdbc.update("UPDATE treasury_transfer SET payload_hash = NULL WHERE entity_id = 1 AND id = ?",
                transferId);
        assertEquals(transferId, treasury.createTransfer(ADMIN, 1, "TR-FX-" + suffix,
                "TR-FX-KEY-" + suffix, bankId, usdBank, new BigDecimal("100.00"), new BigDecimal("110.00"),
                new BigDecimal("100.00"), new BigDecimal("95.00"), DATE));
        assertEquals(64, jdbc.queryForObject("SELECT payload_hash FROM treasury_transfer "
                + "WHERE entity_id = 1 AND id = ?", String.class, transferId).length());
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                "TR-FX-" + suffix, "TR-FX-KEY-" + suffix, bankId, usdBank,
                new BigDecimal("101.00"), new BigDecimal("110.00"),
                new BigDecimal("100.00"), new BigDecimal("95.00"), DATE));
        BankTransfer transfer = treasury.transfer(VIEWER, 1, transferId);
        assertEquals(new BigDecimal("5.00"), transfer.fxDifference());
        assertTrue(transfer.fxJournalId() != null && transfer.fxJournalId() > 0);
        assertThrows(IllegalArgumentException.class,
                () -> treasury.transfer(VIEWER, 1, Long.MAX_VALUE));
        assertEquals(new BigDecimal("400.00"), treasury.bankAccount(VIEWER, 1, bankId).bookBalance());
        assertEquals(new BigDecimal("110.00"), treasury.bankAccount(VIEWER, 1, usdBank).bookBalance());
        long gbpBank = treasury.createBankAccount(ADMIN, 1, "TR-GBP-FX-" + suffix,
                "Treasury GBP FX " + suffix, "GBP", "SIM00FXGBP" + suffix);
        String gbpLine = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-15,2030-06-15,10.00,GBP,Bank,Foreign transfer,EXT-FX-GBP-%s
                """.formatted(suffix);
        long gbpStatement = treasury.importStatement(ADMIN, 1, gbpBank, "TR-FX-GBP-STMT-" + suffix,
                DATE, BigDecimal.ZERO, new BigDecimal("10.00"), gbpLine,
                "TR-FX-GBP-STMT-KEY-" + suffix);
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, gbpStatement).lines().getFirst().id()).isEmpty());
        long lateTransfer = importSingleLine("Unrelated transfer", DATE.plusDays(10),
                new BigDecimal("-50.00"), "EUR", "LATE-TRANSFER");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, lateTransfer).lines().getFirst().id()).isEmpty());
        long lateTransferReference = importSingleLine("TR-FX-" + suffix, DATE.plusDays(10),
                new BigDecimal("-50.00"), "EUR", "LATE-TRANSFER-REF");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, lateTransferReference).lines().getFirst().id()).stream()
                .anyMatch(suggestion -> suggestion.type() == MatchTargetType.TRANSFER_OUT
                        && suggestion.id() == transferId));
        String outCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,-100.00,EUR,Bank,Unrelated transfer,EXT-FX-OUT-%s
                """.formatted(suffix);
        long outStatement = treasury.importStatement(ADMIN, 1, bankId, "TR-FX-OUT-STMT-" + suffix,
                DATE, new BigDecimal("500.00"), new BigDecimal("400.00"), outCsv,
                "TR-FX-OUT-STMT-KEY-" + suffix);
        long outLine = treasury.statement(VIEWER, 1, outStatement).lines().getFirst().id();
        assertTrue(treasury.suggestMatches(VIEWER, 1, outLine).stream().anyMatch(suggestion ->
                suggestion.type() == MatchTargetType.TRANSFER_OUT && suggestion.id() == transferId));
        treasury.matchLines(ADMIN, 1, outLine, List.of(new MatchTarget(
                MatchTargetType.TRANSFER_OUT, transferId, new BigDecimal("100.00"))));
        String inCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-14,2030-06-15,110.00,USD,Bank,Unrelated transfer,EXT-FX-IN-%s
                """.formatted(suffix);
        long inStatement = treasury.importStatement(ADMIN, 1, usdBank, "TR-FX-IN-STMT-" + suffix,
                DATE, BigDecimal.ZERO, new BigDecimal("110.00"), inCsv,
                "TR-FX-IN-STMT-KEY-" + suffix);
        long inLine = treasury.statement(VIEWER, 1, inStatement).lines().getFirst().id();
        assertTrue(treasury.suggestMatches(VIEWER, 1, inLine).stream().anyMatch(suggestion ->
                suggestion.type() == MatchTargetType.TRANSFER_IN && suggestion.id() == transferId));
        treasury.matchLines(ADMIN, 1, inLine, List.of(new MatchTarget(
                MatchTargetType.TRANSFER_IN, transferId, new BigDecimal("110.00"))));
        long closedTransferLine = importSingleLine("TR-FX-" + suffix, DATE,
                new BigDecimal("-100.00"), "EUR", "CLOSED-TRANSFER");
        assertTrue(treasury.suggestMatches(VIEWER, 1,
                treasury.statement(VIEWER, 1, closedTransferLine).lines().getFirst().id()).isEmpty());
        assertTrue(treasury.fxDifferenceTransfers(VIEWER, 1).stream()
                .anyMatch(row -> row.id() == transferId && row.fxDifference().signum() != 0));
        long secondEurBank = treasury.createBankAccount(ADMIN, 1,
                "TR-EUR2-" + suffix, "Treasury EUR2 " + suffix, "EUR",
                "SIM00EUR2" + suffix + "0000000001");
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                "TR-SAME-INVALID-" + suffix, "TR-SAME-INVALID-KEY-" + suffix,
                bankId, secondEurBank, new BigDecimal("10.00"), new BigDecimal("9.00"),
                new BigDecimal("10.00"), new BigDecimal("9.00"), DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                "TR-SAME-INVALID-" + suffix, "TR-SAME-INVALID-KEY-" + suffix,
                bankId, secondEurBank, new BigDecimal("10.00"), new BigDecimal("10.00"),
                new BigDecimal("9.00"), new BigDecimal("10.00"), DATE));
        long sameCurrencyId = treasury.createTransfer(ADMIN, 1, "TR-SAME-" + suffix,
                "TR-SAME-KEY-" + suffix, bankId, secondEurBank,
                new BigDecimal("10.00"), new BigDecimal("10.00"),
                new BigDecimal("10.00"), new BigDecimal("10.00"), DATE);
        var sameCurrency = treasury.transfer(VIEWER, 1, sameCurrencyId);
        assertEquals(new BigDecimal("0.00"), sameCurrency.fxDifference());
        assertTrue(sameCurrency.fxJournalId() == null);
        assertFalse(treasury.fxDifferenceTransfers(VIEWER, 1).stream()
                .anyMatch(row -> row.id() == sameCurrencyId));
        long gainTransfer = treasury.createTransfer(ADMIN, 1, "TR-FX-GAIN-" + suffix,
                "TR-FX-GAIN-KEY-" + suffix, bankId, usdBank,
                new BigDecimal("10.00"), new BigDecimal("11.00"),
                new BigDecimal("10.00"), new BigDecimal("12.00"), DATE);
        assertEquals(new BigDecimal("-2.00"), treasury.transfer(VIEWER, 1, gainTransfer).fxDifference());
        assertTrue(treasury.transfer(VIEWER, 1, gainTransfer).fxJournalId() != null);
        long zeroDifferenceGbpBank = treasury.createBankAccount(ADMIN, 1, "TR-GBP-ZERO-" + suffix,
                "Treasury GBP zero-difference " + suffix, "GBP", "SIM00GBPZERO" + suffix);
        jdbc.update("UPDATE treasury_bank_account SET book_balance = 200.00 WHERE entity_id = 1 AND id = ?",
                zeroDifferenceGbpBank);
        long noDifferenceTransfer = treasury.createTransfer(ADMIN, 1, "TR-FX-NO-DIFF-" + suffix,
                "TR-FX-NO-DIFF-KEY-" + suffix, zeroDifferenceGbpBank, bankId,
                new BigDecimal("100.00"), new BigDecimal("90.00"),
                new BigDecimal("100.00"), new BigDecimal("100.00"), DATE);
        assertEquals(BigDecimal.ZERO.setScale(2),
                treasury.transfer(VIEWER, 1, noDifferenceTransfer).fxDifference());
        assertTrue(treasury.transfer(VIEWER, 1, noDifferenceTransfer).fxJournalId() == null);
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

    /** CSV preview collects independent row and balance problems without persisting statements. */
    @Test
    void previewStatementCsvCollectsMultipleErrorsWithoutWrites() {
        int statementCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM treasury_statement WHERE entity_id = 1", Integer.class);
        var missing = treasury.previewStatementCsv(VIEWER, 1, bankId, null, null, null);
        assertFalse(missing.balanced());
        assertEquals(3, missing.problems().size());
        assertTrue(missing.problems().stream().anyMatch(problem -> problem.contains("opening balance")));
        assertTrue(missing.problems().stream().anyMatch(problem -> problem.contains("CSV content")));
        var blank = treasury.previewStatementCsv(VIEWER, 1, bankId, BigDecimal.ZERO,
                BigDecimal.ZERO, "   ");
        assertFalse(blank.balanced());
        assertTrue(blank.problems().stream().anyMatch(problem -> problem.contains("CSV content")));

        String header = "bookingDate,valueDate,amount,currency,counterparty,reference,externalId";
        var noRows = treasury.previewStatementCsv(VIEWER, 1, bankId, BigDecimal.ZERO,
                BigDecimal.ZERO, header + "\n  \n");
        assertTrue(noRows.problems().stream().anyMatch(problem -> problem.contains("no data rows")));
        var duplicates = treasury.previewStatementCsv(VIEWER, 1, bankId, BigDecimal.ZERO,
                new BigDecimal("20.00"), header + "\n"
                        + "2030-06-14,2030-06-15,10.00,EUR,Customer,R1,DUP-" + suffix + "\n"
                        + "2030-06-14,2030-06-15,10.00,EUR,Customer,R2,DUP-" + suffix);
        assertTrue(duplicates.problems().stream().anyMatch(problem -> problem.contains("Duplicate externalId in CSV")));
        assertTrue(duplicates.problems().stream().anyMatch(problem -> problem.contains("imbalance")));
        assertEquals(statementCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM treasury_statement WHERE entity_id = 1", Integer.class));
    }

    /** With no statement history, forecast opening cash comes from the signed CASH trial balance. */
    @Test
    void cashForecastUsesBookBalanceWhenNoStatements() {
        long cash = accounting.requireMappedAccount(ADMIN, 1, AccountRole.CASH).id();
        long revenue = accounting.requireMappedAccount(ADMIN, 1, AccountRole.REVENUE).id();
        accounting.postBalanced(ADMIN, 1, "TR-OPEN-CASH-" + suffix, "MANUAL",
                "TR-OPEN-CASH-KEY-" + suffix, DATE, "Educational opening cash",
                List.of(new JournalLineRequest(cash, new BigDecimal("100.00"), BigDecimal.ZERO,
                                null, "Cash opening"),
                        new JournalLineRequest(revenue, BigDecimal.ZERO, new BigDecimal("100.00"),
                                null, "Opening revenue")));

        CashForecast forecast = treasury.forecast(VIEWER, 1, DATE, 30);
        assertEquals(new BigDecimal("100.00"), forecast.openingBalance());
        assertEquals(new BigDecimal("100.00"), forecast.projectedClosing());
        assertEquals(1, forecast.lines().size());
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
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "ok");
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

        long overdueInvoice = receivables.createManualInvoice(ADMIN, 1, "TR-AR-OVERDUE-" + suffix,
                "TR-AR-OVERDUE-KEY-" + suffix, customerId, "EUR", DATE.minusDays(1), "DE",
                List.of(new ManualInvoiceLineRequest(null, "Overdue consulting", BigDecimal.ONE,
                        new BigDecimal("100.00"), taxCategory)));
        receivables.postInvoice(ADMIN, 1, overdueInvoice);
        long endBoundaryInvoice = receivables.createManualInvoice(ADMIN, 1, "TR-AR-END-" + suffix,
                "TR-AR-END-KEY-" + suffix, customerId, "EUR", DATE.plusDays(1), "DE",
                List.of(new ManualInvoiceLineRequest(null, "End-boundary consulting", BigDecimal.ONE,
                        new BigDecimal("100.00"), taxCategory)));
        receivables.postInvoice(ADMIN, 1, endBoundaryInvoice);
        long futureInvoice = receivables.createManualInvoice(ADMIN, 1, "TR-AR-FUTURE-" + suffix,
                "TR-AR-FUTURE-KEY-" + suffix, customerId, "EUR", DATE.plusDays(2), "DE",
                List.of(new ManualInvoiceLineRequest(null, "Future consulting", BigDecimal.ONE,
                        new BigDecimal("100.00"), taxCategory)));
        receivables.postInvoice(ADMIN, 1, futureInvoice);

        CashForecast forecast = treasury.forecast(VIEWER, 1, DATE.plusDays(30), 1);
        assertTrue(forecast.disclaimer().contains("ILLUSTRATIVE"));
        assertEquals(new BigDecimal("240.00"), forecast.projectedArInflows());
        assertEquals(new BigDecimal("60.00"), forecast.projectedApOutflows());
        assertTrue(forecast.lines().stream().anyMatch(line -> line.reference().equals("TR-AR-INV-" + suffix)));
        assertTrue(forecast.lines().stream().anyMatch(line -> line.reference().equals("TR-AR-END-" + suffix)));
        assertFalse(forecast.lines().stream().anyMatch(line -> line.reference().equals("TR-AR-OVERDUE-" + suffix)));
        assertFalse(forecast.lines().stream().anyMatch(line -> line.reference().equals("TR-AR-FUTURE-" + suffix)));
        assertTrue(forecast.lines().stream().anyMatch(line -> line.reference().equals("TR-AP-INV-" + suffix)));
        long arPayment1 = receivables.recordPayment(ADMIN, 1, "TR-AR-PAY-BASE-" + suffix,
                "TR-AR-PAY-BASE-KEY-" + suffix, customerId, new BigDecimal("120.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, arPayment1, arInvoice, new BigDecimal("120.00"));
        long arPayment2 = receivables.recordPayment(ADMIN, 1, "TR-AR-PAY-END-" + suffix,
                "TR-AR-PAY-END-KEY-" + suffix, customerId, new BigDecimal("120.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, arPayment2, endBoundaryInvoice, new BigDecimal("120.00"));
        long apPayment = payables.recordPayment(ADMIN, 1, "TR-AP-PAY-FORECAST-" + suffix,
                "TR-AP-PAY-FORECAST-KEY-" + suffix, supplierId, new BigDecimal("60.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, apPayment, apInvoice, new BigDecimal("60.00"));
        CashForecast settled = treasury.forecast(VIEWER, 1, DATE.plusDays(30), 1);
        assertEquals(BigDecimal.ZERO.setScale(2), settled.projectedArInflows());
        assertEquals(BigDecimal.ZERO.setScale(2), settled.projectedApOutflows());
        assertEquals(new BigDecimal("180.00"), settled.openingBalance());
        assertEquals(1, settled.lines().size());
        assertThrows(IllegalArgumentException.class, () -> treasury.forecast(VIEWER, 1, null, 30));
        assertThrows(IllegalArgumentException.class, () -> treasury.forecast(VIEWER, 1, DATE, 0));
        assertThrows(IllegalArgumentException.class, () -> treasury.forecast(VIEWER, 1, DATE, 366));
    }

    /** New executable batches require the exact reservation and retain source-key idempotency. */
    @Test
    void executablePaymentBatchDraftIsReservationBoundAndIdempotent() {
        String sourceKey = "TR-PB-DRAFT-" + suffix;
        long proposalId = createPostedExpenseProposal("DRAFT", supplierId);
        assertThrows(IllegalArgumentException.class, () -> treasury.createExecutablePaymentBatchDraft(
                ADMIN, 1, "TR-PB-REF-" + suffix, sourceKey, DATE, List.of(proposalId)));

        payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId, "TREASURY-PB-" + sourceKey);
        var draft = treasury.createExecutablePaymentBatchDraft(ADMIN, 1, "TR-PB-REF-" + suffix,
                sourceKey, DATE, List.of(proposalId));
        assertEquals(ExecutablePaymentBatchStatus.DRAFT, draft.status());
        assertEquals(new BigDecimal("120.00"), draft.totalAmount());
        assertEquals(List.of(proposalId), draft.lines().stream()
                .map(ExecutablePaymentBatchLine::paymentProposalId).toList());
        assertEquals(draft, treasury.createExecutablePaymentBatchDraft(ADMIN, 1,
                "TR-PB-REF-" + suffix, sourceKey, DATE, List.of(proposalId)));
        assertEquals(draft, treasury.executablePaymentBatchBySourceKey(VIEWER, 1, sourceKey).orElseThrow());
        assertEquals(1, treasury.searchExecutablePaymentBatches(VIEWER, 1, "draft",
                ExecutablePaymentBatchStatus.DRAFT, 0, 10).entries().size());
        assertEquals(ExecutablePaymentBatchStatus.DRAFT,
                treasury.executablePaymentBatchHistory(VIEWER, 1, draft.id()).getFirst().toStatus());
        assertThrows(IllegalArgumentException.class, () -> treasury.createExecutablePaymentBatchDraft(
                ADMIN, 1, "TR-PB-REF-" + suffix, sourceKey, DATE.plusDays(1), List.of(proposalId)));
        assertThrows(SecurityException.class, () -> treasury.createExecutablePaymentBatchDraft(
                VIEWER, 1, "TR-PB-VIEWER-" + suffix, "TR-PB-VIEWER-" + suffix, DATE, List.of(proposalId)));

        platform.createLegalEntity(ADMIN, "TR-PB-OTHER-" + suffix, "Treasury batch other entity", "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("TR-PB-OTHER-" + suffix)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class,
                () -> treasury.executablePaymentBatch(ADMIN, otherEntityId, draft.id()));
    }

    /** Cancellation is terminal, keeps a reason, and leaves reservation release to Workflow. */
    @Test
    void executablePaymentBatchCancellationIsTerminalAndRecordsHistory() {
        String sourceKey = "TR-PB-CANCEL-" + suffix;
        long proposalId = createReservedExpenseProposal("CANCEL", supplierId, sourceKey);
        var draft = treasury.createExecutablePaymentBatchDraft(ADMIN, 1,
                "TR-PB-CANCEL-REF-" + suffix, sourceKey, DATE, List.of(proposalId));

        var cancelled = treasury.cancelExecutablePaymentBatch(ADMIN, 1, draft.id(), "Payment withdrawn");
        assertEquals(ExecutablePaymentBatchStatus.CANCELLED, cancelled.status());
        assertEquals(cancelled, treasury.cancelExecutablePaymentBatch(
                ADMIN, 1, draft.id(), "Payment withdrawn"));
        assertEquals("RESERVED", payables.paymentProposalReservation(ADMIN, 1, proposalId)
                .orElseThrow().status().name());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.cancelExecutablePaymentBatch(ADMIN, 1, draft.id(), "Different reason"));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.approveExecutablePaymentBatch(ADMIN, 1, draft.id()));
        assertEquals(cancelled, treasury.createExecutablePaymentBatchDraft(ADMIN, 1,
                "TR-PB-CANCEL-REF-" + suffix, sourceKey, DATE, List.of(proposalId)));
        payables.releasePaymentProposalReservation(ADMIN, 1, proposalId,
                "TREASURY-PB-" + sourceKey, "Workflow cancellation cleanup");
        assertEquals(List.of(ExecutablePaymentBatchStatus.DRAFT, ExecutablePaymentBatchStatus.CANCELLED),
                treasury.executablePaymentBatchHistory(VIEWER, 1, draft.id()).stream()
                        .map(event -> event.toStatus()).toList());
    }

    /** Treasury records only complete verified Payables results and exact retries are no-ops. */
    @Test
    void executablePaymentBatchRecordsExecutionAndReversal() {
        String sourceKey = "TR-PB-EXEC-" + suffix;
        long firstProposalId = createReservedExpenseProposal("EXEC-A", supplierId, sourceKey);
        long secondProposalId = createReservedExpenseProposal("EXEC-B", supplierId, sourceKey);
        var draft = treasury.createExecutablePaymentBatchDraft(ADMIN, 1,
                "TR-PB-EXEC-REF-" + suffix, sourceKey, DATE, List.of(secondProposalId, firstProposalId));
        var approved = treasury.approveExecutablePaymentBatch(ADMIN, 1, draft.id());
        assertEquals(approved, treasury.approveExecutablePaymentBatch(ADMIN, 1, draft.id()));
        List<ExecutablePaymentBatchLine> executionResults = draft.lines().stream().map(line -> {
            var payment = payables.executeReservedPaymentProposal(ADMIN, 1, line.paymentProposalId(),
                    "TREASURY-PB-" + sourceKey, DATE);
            return new ExecutablePaymentBatchLine(line.paymentProposalId(), line.supplierId(),
                    line.invoiceIds(), line.amount(), line.currency(), payment.id(), payment.journalId(), null);
        }).toList();
        ExecutablePaymentBatchLine lastResult = executionResults.getLast();
        var invalidLastResult = new ExecutablePaymentBatchLine(lastResult.paymentProposalId(),
                lastResult.supplierId(), lastResult.invoiceIds(), lastResult.amount(), lastResult.currency(),
                lastResult.payablePaymentId(), lastResult.paymentJournalId() + 1, null);
        List<ExecutablePaymentBatchLine> incompleteResults = executionResults.size() == 1
                ? List.of(invalidLastResult)
                : List.of(executionResults.getFirst(), invalidLastResult);
        assertThrows(IllegalArgumentException.class, () -> treasury.recordExecutablePaymentBatchExecution(
                ADMIN, 1, draft.id(), incompleteResults));
        var unchanged = treasury.executablePaymentBatch(VIEWER, 1, draft.id());
        assertEquals(ExecutablePaymentBatchStatus.APPROVED, unchanged.status());
        assertTrue(unchanged.lines().stream().allMatch(line -> line.payablePaymentId() == null));
        var executed = treasury.recordExecutablePaymentBatchExecution(ADMIN, 1, draft.id(), executionResults);
        assertEquals(ExecutablePaymentBatchStatus.EXECUTED, executed.status());
        assertEquals(executed, treasury.recordExecutablePaymentBatchExecution(
                ADMIN, 1, draft.id(), executionResults));
        ExecutablePaymentBatchLine firstResult = executionResults.getFirst();
        var alteredResult = new ExecutablePaymentBatchLine(firstResult.paymentProposalId(),
                firstResult.supplierId(), firstResult.invoiceIds(), firstResult.amount(), firstResult.currency(),
                firstResult.payablePaymentId() + 1, firstResult.paymentJournalId(), null);
        assertThrows(IllegalArgumentException.class, () -> treasury.recordExecutablePaymentBatchExecution(
                ADMIN, 1, draft.id(), List.of(alteredResult, executionResults.get(1))));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.cancelExecutablePaymentBatch(ADMIN, 1, draft.id(), "Too late"));

        String reversalReference = "TR-PB-REV-" + suffix;
        String reversalReason = "Correct supplier payment";
        List<ExecutablePaymentBatchLine> reversalResults = executed.lines().stream().map(line -> {
            var reversal = payables.reverseExecutedPaymentProposal(ADMIN, 1, line.paymentProposalId(),
                    line.payablePaymentId(), "TREASURY-PB-" + sourceKey, DATE, reversalReason);
            return new ExecutablePaymentBatchLine(line.paymentProposalId(), line.supplierId(),
                    line.invoiceIds(), line.amount(), line.currency(), line.payablePaymentId(),
                    line.paymentJournalId(), reversal.reversalJournalId());
        }).toList();
        var reversed = treasury.recordExecutablePaymentBatchReversal(ADMIN, 1, draft.id(),
                reversalReference, DATE, reversalReason, reversalResults);
        assertEquals(ExecutablePaymentBatchStatus.REVERSED, reversed.status());
        assertEquals(reversed, treasury.recordExecutablePaymentBatchReversal(ADMIN, 1, draft.id(),
                reversalReference, DATE, reversalReason, reversalResults));
        assertThrows(IllegalArgumentException.class, () -> treasury.recordExecutablePaymentBatchReversal(
                ADMIN, 1, draft.id(), reversalReference, DATE, "Different reason", reversalResults));
        assertTrue(reversed.lines().stream().allMatch(line -> line.reversalJournalId() != null));
        assertEquals(new BigDecimal("120.00"), payables.invoice(VIEWER, 1,
                reversed.lines().getFirst().invoiceIds().getFirst()).openBalance());
        assertEquals(List.of(ExecutablePaymentBatchStatus.DRAFT, ExecutablePaymentBatchStatus.APPROVED,
                        ExecutablePaymentBatchStatus.EXECUTED, ExecutablePaymentBatchStatus.REVERSED),
                treasury.executablePaymentBatchHistory(VIEWER, 1, draft.id()).stream()
                        .map(event -> event.toStatus()).toList());
    }

    /** An active statement match blocks batch reversal before Payables or Accounting effects occur. */
    @Test
    void executablePaymentBatchCannotReverseMatchedPayment() {
        String sourceKey = "TR-PB-MATCH-" + suffix;
        long proposalId = createReservedExpenseProposal("MATCH", supplierId, sourceKey);
        var draft = treasury.createExecutablePaymentBatchDraft(ADMIN, 1,
                "TR-PB-MATCH-REF-" + suffix, sourceKey, DATE, List.of(proposalId));
        treasury.approveExecutablePaymentBatch(ADMIN, 1, draft.id());
        var source = draft.lines().getFirst();
        var payment = payables.executeReservedPaymentProposal(ADMIN, 1, proposalId,
                "TREASURY-PB-" + sourceKey, DATE);
        var execution = new ExecutablePaymentBatchLine(proposalId, source.supplierId(), source.invoiceIds(),
                source.amount(), source.currency(), payment.id(), payment.journalId(), null);
        var executed = treasury.recordExecutablePaymentBatchExecution(ADMIN, 1, draft.id(), List.of(execution));
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                %s,%s,-120.00,EUR,Supplier,%s,EXT-PB-MATCH-%s
                """.formatted(DATE, DATE, payment.reference(), suffix);
        long statementId = treasury.importStatement(ADMIN, 1, bankId, "TR-PB-STMT-" + suffix, DATE,
                new BigDecimal("1000.00"), new BigDecimal("880.00"), csv, "TR-PB-STMT-KEY-" + suffix);
        long statementLineId = treasury.statement(VIEWER, 1, statementId).lines().getFirst().id();
        treasury.matchLines(ADMIN, 1, statementLineId,
                List.of(new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, payment.id(), new BigDecimal("120.00"))));
        var impossibleReversal = new ExecutablePaymentBatchLine(proposalId, source.supplierId(),
                source.invoiceIds(), source.amount(), source.currency(), payment.id(), payment.journalId(),
                Long.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> treasury.recordExecutablePaymentBatchReversal(
                ADMIN, 1, draft.id(), "TR-PB-MATCH-REV-" + suffix, DATE, "Matched payment",
                List.of(impossibleReversal)));
        assertEquals(ExecutablePaymentBatchStatus.EXECUTED,
                treasury.executablePaymentBatch(VIEWER, 1, executed.id()).status());
        assertTrue(payables.paymentProposalReversal(VIEWER, 1, proposalId).isEmpty());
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

    @Test
    void allocatedRefundSuggestionsAndActiveGroupsTrackPartialAndManyToOneMatches() {
        RefundFixture fixture = allocatedRefund("MATCH");
        ReceivableAllocatedPaymentRefund refund = fixture.refund();
        assertEquals(refund, receivables.refundAllocatedPayment(ADMIN, 1, refund.reference(), fixture.request()));

        long statementId = importSingleLine(refund.reference(), refund.refundDate().plusDays(1),
                new BigDecimal("-84.00"), "EUR", "REFUND-PARTIAL");
        long lineId = treasury.statement(VIEWER, 1, statementId).lines().getFirst().id();
        assertTrue(treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, lineId).isEmpty());
        MatchSuggestion suggestion = refundSuggestion(treasury.suggestMatches(VIEWER, 1, lineId), refund.id());
        assertEquals(new BigDecimal("84.00"), suggestion.amount());
        assertEquals(refund.refundDate(), suggestion.date());
        assertEquals(1L, treasury.suggestMatches(VIEWER, 1, lineId).stream()
                .filter(candidate -> candidate.type() == MatchTargetType.RECEIVABLE_REFUND
                        && candidate.id() == refund.id()).count());
        assertEquals(new BigDecimal("84.00"), refundSuggestion(treasury.reconcileReport(
                VIEWER, 1, bankId, DATE.plusDays(2)).unmatchedBookItems(), refund.id()).amount());

        treasury.matchLines(ADMIN, 1, lineId, List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                refund.id(), new BigDecimal("30.00"))));
        long firstGroupId = treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, lineId).getFirst();
        assertEquals(new BigDecimal("54.00"), refundSuggestion(
                treasury.suggestMatches(VIEWER, 1, lineId), refund.id()).amount());
        assertEquals(new BigDecimal("54.00"), refundSuggestion(treasury.reconcileReport(
                VIEWER, 1, bankId, DATE.plusDays(2)).unmatchedBookItems(), refund.id()).amount());
        treasury.matchLines(ADMIN, 1, lineId, List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                refund.id(), new BigDecimal("10.00"))));
        long secondGroupId = treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, lineId).getLast();
        assertEquals(List.of(firstGroupId, secondGroupId),
                treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, lineId));
        assertEquals(new BigDecimal("44.00"), refundSuggestion(
                treasury.suggestMatches(VIEWER, 1, lineId), refund.id()).amount());
        treasury.unmatch(ADMIN, 1, firstGroupId, "Reconcile the remaining lines separately");
        assertEquals(List.of(secondGroupId), treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, lineId));
        assertEquals(new BigDecimal("74.00"), refundSuggestion(
                treasury.suggestMatches(VIEWER, 1, lineId), refund.id()).amount());
        treasury.unmatch(ADMIN, 1, secondGroupId, "Release the second partial group");
        assertTrue(treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, lineId).isEmpty());
        assertEquals(StatementLineStatus.UNMATCHED,
                treasury.statement(VIEWER, 1, statementId).lines().getFirst().status());
        assertEquals(new BigDecimal("84.00"), refundSuggestion(
                treasury.suggestMatches(VIEWER, 1, lineId), refund.id()).amount());

        long outsideDateStatement = importSingleLine(refund.reference(), refund.refundDate().plusDays(10),
                new BigDecimal("-84.00"), "EUR", "REFUND-OUTSIDE-DATE");
        long outsideDateLine = treasury.statement(VIEWER, 1, outsideDateStatement).lines().getFirst().id();
        assertEquals(refund.id(), refundSuggestion(
                treasury.suggestMatches(VIEWER, 1, outsideDateLine), refund.id()).id());

        long firstStatementId = importSingleLine(refund.reference(), refund.refundDate().plusDays(1),
                new BigDecimal("-40.00"), "EUR", "REFUND-MANY-ONE-A");
        long secondStatementId = importSingleLine(refund.reference(), refund.refundDate().plusDays(1),
                new BigDecimal("-44.00"), "EUR", "REFUND-MANY-ONE-B");
        long firstLineId = treasury.statement(VIEWER, 1, firstStatementId).lines().getFirst().id();
        long secondLineId = treasury.statement(VIEWER, 1, secondStatementId).lines().getFirst().id();
        treasury.matchManyToOne(ADMIN, 1, List.of(firstLineId, secondLineId),
                new MatchTarget(MatchTargetType.RECEIVABLE_REFUND, refund.id(), new BigDecimal("84.00")));
        long manyToOneGroupId = treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, firstLineId).getFirst();
        assertEquals(List.of(manyToOneGroupId),
                treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, secondLineId));
        treasury.unmatch(ADMIN, 1, manyToOneGroupId, "Correct the bank statement allocation");
        assertEquals(StatementLineStatus.UNMATCHED,
                treasury.statement(VIEWER, 1, firstStatementId).lines().getFirst().status());
        assertEquals(StatementLineStatus.UNMATCHED,
                treasury.statement(VIEWER, 1, secondStatementId).lines().getFirst().status());
    }

    @Test
    void allocatedRefundMatchesRejectWrongSignCurrencyEntityAndExcessAmount() {
        ReceivableAllocatedPaymentRefund refund = allocatedRefund("VALIDATION").refund();
        MatchTarget target = new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                refund.id(), new BigDecimal("84.00"));
        long positiveStatement = importSingleLine(refund.reference(), refund.refundDate().plusDays(1),
                new BigDecimal("84.00"), "EUR", "REFUND-POSITIVE");
        long positiveLineId = treasury.statement(VIEWER, 1, positiveStatement).lines().getFirst().id();
        assertFalse(treasury.suggestMatches(VIEWER, 1, positiveLineId).stream()
                .anyMatch(candidate -> candidate.type() == MatchTargetType.RECEIVABLE_REFUND
                        && candidate.id() == refund.id()));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchLines(ADMIN, 1, positiveLineId, List.of(target)));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchManyToOne(ADMIN, 1, List.of(positiveLineId), target));

        long excessiveStatement = importSingleLine(refund.reference(), refund.refundDate().plusDays(1),
                new BigDecimal("-85.00"), "EUR", "REFUND-EXCESSIVE");
        long excessiveLineId = treasury.statement(VIEWER, 1, excessiveStatement).lines().getFirst().id();
        MatchTarget excessiveTarget = new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                refund.id(), new BigDecimal("85.00"));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchLines(ADMIN, 1, excessiveLineId, List.of(excessiveTarget)));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchManyToOne(ADMIN, 1, List.of(excessiveLineId), excessiveTarget));

        long gbpBankId = treasury.createBankAccount(ADMIN, 1, "TR-GBP-" + suffix,
                "Treasury GBP " + suffix, "GBP", "SIM00TRGBP" + suffix + "0000000001");
        long wrongCurrencyStatement = importSingleLine(1, gbpBankId, refund.reference(),
                refund.refundDate().plusDays(1), new BigDecimal("-84.00"), "GBP", "REFUND-CURRENCY");
        long wrongCurrencyLineId = treasury.statement(VIEWER, 1, wrongCurrencyStatement).lines().getFirst().id();
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchLines(ADMIN, 1, wrongCurrencyLineId, List.of(target)));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchManyToOne(ADMIN, 1, List.of(wrongCurrencyLineId), target));

        String otherCode = "TR-REFUND-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other refund entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, otherCode);
        long otherBankId = treasury.createBankAccount(ADMIN, otherEntityId, "TR-OTHER-" + suffix,
                "Other treasury " + suffix, "EUR", "SIM00TROTHER" + suffix + "0000000001");
        long otherStatement = importSingleLine(otherEntityId, otherBankId, refund.reference(),
                refund.refundDate().plusDays(1), new BigDecimal("-84.00"), "EUR", "REFUND-ENTITY");
        long otherLineId = treasury.statement(VIEWER, otherEntityId, otherStatement).lines().getFirst().id();
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchLines(ADMIN, otherEntityId, otherLineId, List.of(target)));
        assertThrows(IllegalArgumentException.class,
                () -> treasury.matchManyToOne(ADMIN, otherEntityId, List.of(otherLineId), target));
        assertTrue(treasury.activeMatchGroupIdsForStatementLine(VIEWER, otherEntityId, otherLineId).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> treasury.activeMatchGroupIdsForStatementLine(VIEWER, 1, Long.MAX_VALUE));
    }

    @Test
    void allocatedRefundWithEitherReversedJournalIsNotSuggestedOrMatched() {
        for (String journalKind : List.of("CREDIT", "REFUND")) {
            ReceivableAllocatedPaymentRefund refund = allocatedRefund("REVERSED-" + journalKind).refund();
            long statementId = importSingleLine(refund.reference(), refund.refundDate().plusDays(1),
                    new BigDecimal("-84.00"), "EUR", "REFUND-REVERSED-" + journalKind);
            long lineId = treasury.statement(VIEWER, 1, statementId).lines().getFirst().id();
            long sourceJournalId = journalKind.equals("CREDIT")
                    ? refund.creditJournalId() : refund.refundJournalId();
            accounting.reverseJournal(ADMIN, 1, sourceJournalId,
                    "TR-RV-" + journalKind + "-" + suffix,
                    DATE.plusDays(2), "Reverse source evidence for Treasury regression coverage");

            assertFalse(treasury.suggestMatches(VIEWER, 1, lineId).stream()
                    .anyMatch(candidate -> candidate.type() == MatchTargetType.RECEIVABLE_REFUND
                            && candidate.id() == refund.id()));
            assertFalse(treasury.reconcileReport(VIEWER, 1, bankId, DATE.plusDays(2)).unmatchedBookItems().stream()
                    .anyMatch(candidate -> candidate.type() == MatchTargetType.RECEIVABLE_REFUND
                            && candidate.id() == refund.id()));
            assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, 1, lineId,
                    List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                            refund.id(), new BigDecimal("84.00")))));
        }
    }

    private long createReservedExpenseProposal(String scenario, long proposalSupplierId,
                                               String batchSourceKey) {
        long proposalId = createPostedExpenseProposal(scenario, proposalSupplierId);
        payables.reservePaymentProposalForBatch(ADMIN, 1, proposalId,
                "TREASURY-PB-" + batchSourceKey);
        return proposalId;
    }

    private long createPostedExpenseProposal(String scenario, long proposalSupplierId) {
        String invoiceReference = "TR-PB-INV-" + suffix + "-" + scenario;
        long invoiceId = payables.createExpenseInvoice(ADMIN, 1, invoiceReference,
                invoiceReference + "-KEY", proposalSupplierId, DATE, invoiceReference + "-SUP", "EUR",
                "Treasury executable batch test",
                List.of(new ExpenseLineRequest("Office supplies", new BigDecimal("100.00"), taxCategory)));
        payables.submitForApproval(ADMIN, 1, invoiceId, null);
        payables.approve(ADMIN, 1, invoiceId, "Approve executable batch fixture");
        payables.postInvoice(ADMIN, 1, invoiceId);
        return payables.createPaymentProposal(ADMIN, 1, "TR-PB-PROP-" + suffix + "-" + scenario,
                "TR-PB-PROP-KEY-" + suffix + "-" + scenario, DATE, proposalSupplierId, List.of(invoiceId));
    }

    private long importSingleLine(String reference, LocalDate valueDate, BigDecimal amount,
                                  String currency, String externalSuffix) {
        return importSingleLine(1, bankId, reference, valueDate, amount, currency, externalSuffix);
    }

    private long importSingleLine(long entityId, long bankAccountId, String reference, LocalDate valueDate,
                                  BigDecimal amount, String currency, String externalSuffix) {
        String token = suffix + "-" + externalSuffix + "-" + RUN.incrementAndGet();
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                %s,%s,%s,%s,Counterparty,%s,EXT-%s
                """.formatted(valueDate, valueDate, amount.toPlainString(), currency, reference, token);
        BigDecimal opening = new BigDecimal("1000.00");
        return treasury.importStatement(ADMIN, entityId, bankAccountId, "TR-SUGGEST-" + token, valueDate,
                opening, opening.add(amount), csv, "TR-SUGGEST-KEY-" + token);
    }

    private RefundFixture allocatedRefund(String scenario) {
        String token = suffix + "-" + RUN.incrementAndGet();
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "TR-BK-" + token,
                "Treasury refund book " + scenario + " " + token, PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("70.00"), taxCategory);
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "TR-WH-" + token,
                "Treasury return warehouse " + token, null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Main bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "TR-RCV-" + token, binId,
                DATE.minusDays(1), "Opening stock for refund matching", List.of(new StockItemRequest(
                        skuId, new BigDecimal("3"), "EA", new BigDecimal("20.00"), null, null,
                        List.of(), "Treasury refund matching stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);

        long orderId = sales.createOrder(ADMIN, 1, "TR-ORD-" + token, customerId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "TR-RSV-" + token,
                new BigDecimal("2"), DATE, null, null);
        long waveId = fulfillment.createPickWave(ADMIN, 1, "TR-WAVE-" + token, orderId,
                List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, 1, waveId);
        fulfillment.recordPick(ADMIN, 1, waveId, 1, new BigDecimal("2"));
        long shipmentId = fulfillment.createShipment(ADMIN, 1, "TR-SHIP-" + token, waveId,
                "Receiving desk", "10 Example Street", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, 1, shipmentId, "TR-PARCEL-" + token,
                "Carton", BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, 1, shipmentId, parcelId, 1, new BigDecimal("2"));
        var rate = fulfillment.simulateRates(ADMIN, 1, shipmentId, "TR-RATE-" + token).getFirst();
        fulfillment.selectRate(ADMIN, 1, shipmentId, rate.id());
        fulfillment.markPacked(ADMIN, 1, shipmentId);
        fulfillment.confirmShipment(ADMIN, 1, shipmentId);
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "TR-INV-" + token,
                "TR-INV-KEY-" + token, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long paymentId = receivables.recordPayment(ADMIN, 1, "TR-PAY-" + token,
                "TR-PAY-KEY-" + token, customerId, new BigDecimal("168.00"), "EUR", DATE);
        String allocationReference = "TR-ALLOC-" + token;
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, allocationReference,
                new BigDecimal("168.00"));
        long salesReturnId = sales.requestReturn(ADMIN, 1, orderId, "TR-SR-" + token,
                "TR-SR-KEY-" + token, "Damaged unit returned for Treasury matching",
                List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));
        sales.decideReturn(ADMIN, 1, salesReturnId, true, "Return approved.");
        long fulfillmentReturnId = fulfillment.receiveReturn(ADMIN, 1, "TR-FRET-" + token,
                salesReturnId, List.of(new ReturnLineRequest(1, BigDecimal.ONE)));
        fulfillment.inspectReturnLine(ADMIN, 1, fulfillmentReturnId, 1,
                ReturnCondition.DAMAGED, "Damaged on arrival.");
        ReceivableAllocatedRefundRequest request = new ReceivableAllocatedRefundRequest(paymentId, invoiceId,
                allocationReference, salesReturnId, fulfillmentReturnId, "TR-CREDIT-" + token,
                DATE.plusDays(1), "Allocated customer refund for damaged return",
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        String refundReference = "TR-REFUND-" + token;
        ReceivableAllocatedPaymentRefund refund = receivables.refundAllocatedPayment(
                ADMIN, 1, refundReference, request);
        return new RefundFixture(refund, request);
    }

    private MatchSuggestion refundSuggestion(List<MatchSuggestion> suggestions, long refundId) {
        return suggestions.stream().filter(candidate -> candidate.type() == MatchTargetType.RECEIVABLE_REFUND
                && candidate.id() == refundId).findFirst().orElseThrow();
    }

    private record RefundFixture(ReceivableAllocatedPaymentRefund refund,
                                 ReceivableAllocatedRefundRequest request) {}

    private void assertImportRejected(long bankAccountId, String reference, LocalDate statementDate,
                                      BigDecimal openingBalance, BigDecimal closingBalance,
                                      String csvContent, String sourceKey) {
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, 1,
                bankAccountId, reference, statementDate, openingBalance, closingBalance,
                csvContent, sourceKey));
    }
}
