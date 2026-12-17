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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableCreditLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.SupplierStatement;
import org.kitchensink.erp.payables.api.SupplierStatementLine;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies supplier statement date, activity, balance and entity boundaries through the public API. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_supplier_statement_boundaries;DB_CLOSE_DELAY=-1",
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
class PayablesQaSupplierStatementBoundaryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate FROM = LocalDate.of(2030, 6, 15);
    private static final LocalDate TO = FROM.plusDays(10);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private PayablesService payables;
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
    private String supplierReference;

    /** Creates entity-owned supplier, item, tax and fiscal-period fixtures. */
    @BeforeEach
    void setUp() {
        ensureProcurementApprover();
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        supplierReference = "AP-STMT-SUP-" + suffix;
        String supplierIdentifier = "AP-STMT-VENDOR-" + suffix;
        supplierId = crm.createAccount(ADMIN, 1, supplierReference,
                "AP statement supplier " + suffix, AccountType.ORGANIZATION, null, null, supplierIdentifier);
        String family = "AP-STMT-FAM-" + suffix;
        String category = "AP-STMT-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "AP statement family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "AP statement category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "AP-STMT-SKU-" + suffix, "AP statement item " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "AP-STMT-VAT20-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Exclusive 20 percent statement test " + suffix);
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

    /** Inclusive start/end dates include invoices, credits and allocations with exact running balances. */
    @Test
    void statementIncludesBoundaryActivityAndExcludesOutsideDates() {
        LocalDate beforeFrom = FROM.minusDays(1);
        LocalDate afterTo = TO.plusDays(1);
        long openingInvoice = postedInvoice("BEFORE", beforeFrom, new BigDecimal("2"));
        payables.postCreditNote(ADMIN, 1, credit("BEFORE", openingInvoice, beforeFrom, new BigDecimal("0.5")));
        long openingPayment = payables.recordPayment(ADMIN, 1, "AP-STMT-PAY-" + suffix + "-BEFORE",
                "AP-STMT-PAY-KEY-" + suffix + "-BEFORE", supplierId, new BigDecimal("24.00"), "EUR", beforeFrom);
        payables.allocatePayment(ADMIN, 1, openingPayment, openingInvoice, new BigDecimal("24.00"));

        long startInvoice = postedInvoice("FROM", FROM, new BigDecimal("2"));
        long startCredit = credit("FROM", startInvoice, FROM, new BigDecimal("0.5"));
        payables.postCreditNote(ADMIN, 1, startCredit);

        long endInvoice = postedInvoice("TO", TO, BigDecimal.ONE);
        long endPayment = payables.recordPayment(ADMIN, 1, "AP-STMT-PAY-" + suffix + "-TO",
                "AP-STMT-PAY-KEY-" + suffix + "-TO", supplierId, new BigDecimal("24.00"), "EUR", TO);
        payables.allocatePayment(ADMIN, 1, endPayment, endInvoice, new BigDecimal("24.00"));

        postedInvoice("AFTER", afterTo, BigDecimal.ONE);

        SupplierStatement statement = payables.supplierStatement(VIEWER, 1, supplierId, FROM, TO);

        assertEquals(supplierId, statement.supplierId());
        assertEquals(supplierReference, statement.supplierReference());
        assertEquals("AP statement supplier " + suffix, statement.supplierName());
        assertEquals("EUR", statement.currency());
        assertEquals(FROM, statement.from());
        assertEquals(TO, statement.to());
        assertEquals(new BigDecimal("48.00"), statement.openingBalance());
        assertEquals(new BigDecimal("144.00"), statement.closingBalance());
        assertEquals(List.of(
                new SupplierStatementLine(FROM, "CREDIT", "AP-STMT-CREDIT-" + suffix + "-FROM",
                        new BigDecimal("0.00"), new BigDecimal("24.00"), new BigDecimal("24.00")),
                new SupplierStatementLine(FROM, "INVOICE", "AP-STMT-INV-" + suffix + "-FROM",
                        new BigDecimal("96.00"), new BigDecimal("0.00"), new BigDecimal("120.00")),
                new SupplierStatementLine(TO, "INVOICE", "AP-STMT-INV-" + suffix + "-TO",
                        new BigDecimal("48.00"), new BigDecimal("0.00"), new BigDecimal("168.00")),
                new SupplierStatementLine(TO, "PAYMENT", "AP-STMT-PAY-" + suffix + "-TO",
                        new BigDecimal("0.00"), new BigDecimal("24.00"), new BigDecimal("144.00"))),
                statement.lines());
        assertEquals(new BigDecimal("192.00"), payables.supplierOpenBalance(VIEWER, 1, supplierId),
                "The later invoice affects the all-time balance but must not leak into this statement period.");
        assertEquals(statement, payables.supplierStatement(VIEWER, 1, supplierId, FROM, TO));
    }

    /** Empty suppliers return zero balances; invalid ranges and foreign supplier IDs are rejected. */
    @Test
    void emptySupplierAndEntityBoundariesAreEnforced() {
        long emptySupplier = crm.createAccount(ADMIN, 1, "AP-STMT-EMPTY-" + suffix,
                "Empty statement supplier " + suffix, AccountType.ORGANIZATION, null,
                null, "AP-STMT-EMPTY-VENDOR-" + suffix);
        SupplierStatement empty = payables.supplierStatement(VIEWER, 1, emptySupplier, FROM, TO);

        assertEquals(new BigDecimal("0.00"), empty.openingBalance());
        assertEquals(new BigDecimal("0.00"), empty.closingBalance());
        assertTrue(empty.lines().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> payables.supplierStatement(VIEWER, 1, emptySupplier, TO, FROM));

        String otherEntityCode = "AP-STMT-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Other statement entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        assertThrows(SecurityException.class,
                () -> payables.supplierStatement(VIEWER, otherEntityId, supplierId, FROM, TO));
        assertThrows(IllegalArgumentException.class,
                () -> payables.supplierStatement(ADMIN, otherEntityId, supplierId, FROM, TO));
    }

    private long postedInvoice(String token, LocalDate invoiceDate, BigDecimal quantity) {
        String orderReference = "AP-STMT-PO-" + suffix + "-" + token;
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, orderReference, supplierId, "EUR", invoiceDate,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, "EA", new BigDecimal("40.00"),
                        "Supplier statement test item")));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within approval limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId,
                "AP-STMT-ACK-" + suffix + "-" + token, invoiceDate);
        procurement.recordReceipt(ADMIN, 1, orderId, "AP-STMT-RCV-" + suffix + "-" + token,
                "AP-STMT-RCV-KEY-" + suffix + "-" + token, invoiceDate,
                List.of(new PurchaseReceiptLineRequest(1, quantity, "EA", null, null)));
        String reference = "AP-STMT-INV-" + suffix + "-" + token;
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, reference, reference + "-KEY", supplierId,
                orderId, invoiceDate, "AP-STMT-SUP-" + suffix + "-" + token,
                List.of(new PayableInvoiceLineRequest(1, quantity, new BigDecimal("40.00"),
                        taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private long credit(String token, long invoiceId, LocalDate creditDate, BigDecimal quantity) {
        String reference = "AP-STMT-CREDIT-" + suffix + "-" + token;
        return payables.createCreditNote(ADMIN, 1, reference, reference + "-KEY", invoiceId, creditDate,
                List.of(new PayableCreditLineRequest(1, quantity)));
    }
}