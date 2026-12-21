// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableCreditStatus;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableReturnCreditLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies return-linked credits fail closed against reversed journals on persistent H2. */
class PayablesReturnCreditPersistentH2Test {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration";

    /** Reversing either source journal before its credit operation must leave no posted supplier credit. */
    @Test
    void reversedReceiptAndInvoiceSourcesRejectReturnCredits(@TempDir Path temporaryDirectory) {
        try (ConfigurableApplicationContext context = start(temporaryDirectory.resolve("payables-return-guard"))) {
            PlatformService platform = context.getBean(PlatformService.class);
            CrmService crm = context.getBean(CrmService.class);
            CatalogService catalog = context.getBean(CatalogService.class);
            PricingService pricing = context.getBean(PricingService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            ProcurementService procurement = context.getBean(ProcurementService.class);
            PayablesService payables = context.getBean(PayablesService.class);
            TestData data = initialize(platform, crm, catalog, pricing, procurement, payables);

            ReturnCreditFixture reversedReceipt = prepareReturnInvoice(data, accounting, procurement,
                    payables, "R1");
            accounting.reverseJournal(ADMIN, 1, reversedReceipt.receiptJournalId(), "AP-RET-REV-R1",
                    DATE.plusDays(2), "Reverse source receipt accrual");
            assertThrows(IllegalArgumentException.class,
                    () -> createReturnCredit(payables, reversedReceipt, "R1"));
            assertEquals(0, payables.searchCreditNotes(VIEWER, 1, "AP-RET-CREDIT-R1",
                    PayableCreditStatus.DRAFT, 0, 10).total());

            ReturnCreditFixture reversedInvoice = prepareReturnInvoice(data, accounting, procurement,
                    payables, "R2");
            long invoiceCredit = createReturnCredit(payables, reversedInvoice, "R2");
            accounting.reverseJournal(ADMIN, 1, reversedInvoice.invoiceJournalId(), "AP-RET-REV-R2",
                    DATE.plusDays(2), "Reverse source AP invoice");
            assertThrows(IllegalArgumentException.class, () -> payables.postCreditNote(ADMIN, 1, invoiceCredit));
            assertEquals(PayableCreditStatus.DRAFT, payables.creditNote(VIEWER, 1, invoiceCredit).status());
            assertNoCreditJournal(accounting, "AP-RET-CREDIT-R2");

            ReturnCreditFixture receiptReversedAfterDraft = prepareReturnInvoice(data, accounting, procurement,
                    payables, "R3");
            long receiptCredit = createReturnCredit(payables, receiptReversedAfterDraft, "R3");
            accounting.reverseJournal(ADMIN, 1, receiptReversedAfterDraft.receiptJournalId(), "AP-RET-REV-R3",
                    DATE.plusDays(2), "Reverse receipt accrual after credit draft");
            assertThrows(IllegalArgumentException.class, () -> payables.postCreditNote(ADMIN, 1, receiptCredit));
            assertEquals(PayableCreditStatus.DRAFT, payables.creditNote(VIEWER, 1, receiptCredit).status());
            assertNoCreditJournal(accounting, "AP-RET-CREDIT-R3");
            assertEquals(JournalStatus.REVERSED,
                    accounting.journal(VIEWER, 1, reversedReceipt.receiptJournalId()).status());
        }
    }

    /** Builds entity, supplier, SKU, tax, fiscal-period and posting settings through module APIs. */
    private static TestData initialize(PlatformService platform, CrmService crm, CatalogService catalog,
                                       PricingService pricing, ProcurementService procurement,
                                       PayablesService payables) {
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        try {
            platform.localActor(APPROVER.id());
        } catch (IllegalArgumentException exception) {
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
        }
        long supplierId = crm.createAccount(ADMIN, 1, "AP-RET-SUP", "Return credit supplier",
                AccountType.ORGANIZATION, null, null, "AP-RET-VENDOR");
        catalog.createFamily(ADMIN, 1, "AP-RET-FAMILY", "Return credit family");
        catalog.createCategory(ADMIN, 1, "AP-RET-CATEGORY", "Return credit category", null);
        if (catalog.searchUnits(ADMIN, 1, "EA", 0, 100).entries().stream()
                .noneMatch(unit -> unit.code().equals("EA"))) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "AP-RET-SKU", "Return credit item",
                "AP-RET-FAMILY", "AP-RET-CATEGORY", "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        String taxCategory = "VAT20-RET";
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Return credit VAT");
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
        return new TestData(supplierId, skuId, taxCategory);
    }

    /** Creates a posted PO invoice, its receipt accrual journal, and a recorded physical supplier return. */
    private static ReturnCreditFixture prepareReturnInvoice(TestData data, AccountingService accounting,
                                                             ProcurementService procurement,
                                                             PayablesService payables, String token) {
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, "AP-RET-PO-" + token, data.supplierId(),
                "EUR", DATE, List.of(new PurchaseOrderLineRequest(data.skuId(), new BigDecimal("10"), "EA",
                        new BigDecimal("10.00"), "Return credit item")));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within approval limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "ACK-" + token, DATE);
        long receiptId = procurement.recordReceipt(ADMIN, 1, orderId, "AP-RET-RCV-" + token,
                "AP-RET-RCV-KEY-" + token, DATE,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", null, null)));
        procurement.amendPurchaseOrderLine(ADMIN, 1, orderId, 1, new BigDecimal("10"),
                new BigDecimal("12.00"), "Amend PO price after the receipt");
        long inventory = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INVENTORY).id();
        long receiptAccrual = accounting.requireMappedAccount(ADMIN, 1, AccountRole.RECEIPT_ACCRUAL).id();
        long receiptJournalId = accounting.postBalanced(ADMIN, 1, "AP-RET-ACC-" + token,
                "PROCUREMENT-RECEIPT", "RECEIPT:" + receiptId + ":LINE:1", DATE,
                "Supplier receipt inventory accrual",
                List.of(new JournalLineRequest(inventory, new BigDecimal("40.00"), BigDecimal.ZERO,
                                null, "Procurement receipt line 1"),
                        new JournalLineRequest(receiptAccrual, BigDecimal.ZERO, new BigDecimal("40.00"),
                                null, "Procurement receipt line 1")));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-RET-INV-" + token,
                "AP-RET-INV-KEY-" + token, data.supplierId(), orderId, DATE, "AP-RET-SUP-INV-" + token,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("4"), new BigDecimal("12.00"),
                        data.taxCategory(), receiptId, 1)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        long invoiceJournalId = payables.invoice(VIEWER, 1, invoiceId).journalId();
        long supplierReturnId = procurement.returnToSupplier(ADMIN, 1, receiptId, 1,
                "AP-RET-RETURN-" + token, new BigDecimal("2"), DATE.plusDays(1), "Return received units");
        return new ReturnCreditFixture(invoiceId, supplierReturnId, receiptJournalId, invoiceJournalId);
    }

    /** Creates a return-linked credit draft for the fixture's single returned invoice line. */
    private static long createReturnCredit(PayablesService payables, ReturnCreditFixture fixture, String token) {
        return payables.createReturnCreditNote(ADMIN, 1, "AP-RET-CREDIT-" + token,
                "AP-RET-CREDIT-KEY-" + token, fixture.invoiceId(), DATE.plusDays(1),
                List.of(new PayableReturnCreditLineRequest(fixture.supplierReturnId(), 1, new BigDecimal("2"))));
    }

    /** Verifies a failed post did not create an Accounting supplier-credit journal. */
    private static void assertNoCreditJournal(AccountingService accounting, String reference) {
        var matches = accounting.searchJournals(ADMIN, 1, reference, null, 0, 100);
        assertTrue(matches.entries().stream().noneMatch(journal -> "SUPPLIER-CREDIT".equals(journal.sourceType())
                && reference.equals(journal.sourceReference())));
    }

    /** Starts Payables with its real module APIs and Flyway migrations against file-backed H2. */
    private static ConfigurableApplicationContext start(Path database) {
        return new SpringApplicationBuilder(PayablesTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath().normalize()
                                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000",
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false",
                        "spring.main.banner-mode=off")
                .run();
    }

    /** Required identifiers for one independently reversed return scenario. */
    private record ReturnCreditFixture(long invoiceId, long supplierReturnId,
                                       long receiptJournalId, long invoiceJournalId) {}

    /** Supplier, product and tax identifiers shared by the isolated scenarios. */
    private record TestData(long supplierId, long skuId, String taxCategory) {}
}