// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.internal;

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
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.procurement.api.SupplierReturn;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Independently verifies the Procurement supplier-return posting guard through public APIs only. */
@SpringBootTest(classes = ProcurementTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:procurement_supplier_return_qa;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration"
})
class ProcurementSupplierReturnIndependentQaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2035, 2, 1);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private ProcurementService procurement;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;

    private long entityId;
    private long supplierId;
    private long skuId;
    private String unitCode;
    private String suffix;
    private Actor approver;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        String entityCode = "QAPR-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "QA Procurement return entity " + suffix, "EUR");
        entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        String approverId = "qa-return-approver-" + suffix;
        platform.createLocalPersona(ADMIN, approverId, "QA return approver " + suffix, Actor.Role.ADMIN);
        approver = platform.localActor(approverId);
        supplierId = crm.createAccount(ADMIN, entityId, "QASUP-" + suffix, "QA Supplier " + suffix,
                AccountType.ORGANIZATION, null, null, "QA-VENDOR-" + suffix);
        unitCode = "QAU-" + suffix;
        String family = "QAF-" + suffix;
        String category = "QAC-" + suffix;
        catalog.createUnit(ADMIN, entityId, unitCode, "QA Each " + suffix, "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entityId, family, "QA supplier-return family " + suffix);
        catalog.createCategory(ADMIN, entityId, category, "QA supplier-return category " + suffix, null);
        skuId = catalog.createProduct(ADMIN, entityId, "QASKU-" + suffix, "QA supplier-return item " + suffix,
                family, category, unitCode, TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
    }

    /** Financial posting is one-way: posted returns cannot be reversed, and reversed returns cannot be posted. */
    @Test
    void financialPostingPreventsRecordOnlyReversal() {
        long orderId = acknowledgedOrder("PO-POSTED-" + suffix);
        long receiptId = recordedReceipt(orderId, "DELIVERY-POSTED-" + suffix, "RECEIPT-POSTED-" + suffix);
        long postedReturnId = procurement.returnToSupplier(ADMIN, entityId, receiptId, 1,
                "RETURN-POSTED-" + suffix, new BigDecimal("2"), DATE, "Return awaiting Workflow posting");

        SupplierReturn initial = procurement.supplierReturn(ADMIN, entityId, postedReturnId);
        assertEquals("RECORDED", initial.status());
        assertFalse(initial.financiallyPosted());
        procurement.markSupplierReturnFinanciallyPosted(ADMIN, entityId, postedReturnId);
        procurement.markSupplierReturnFinanciallyPosted(ADMIN, entityId, postedReturnId);
        SupplierReturn posted = procurement.supplierReturn(ADMIN, entityId, postedReturnId);
        assertTrue(posted.financiallyPosted());
        assertEquals(posted, procurement.searchSupplierReturns(ADMIN, entityId, "RETURN-POSTED-" + suffix,
                0, 10).entries().getFirst());
        assertThrows(IllegalArgumentException.class, () -> procurement.reverseSupplierReturn(ADMIN, entityId,
                postedReturnId, "REV-POSTED-" + suffix, DATE.plusDays(1), "Financially posted return"));

        long unpostedReturnId = procurement.returnToSupplier(ADMIN, entityId, receiptId, 1,
                "RETURN-UNPOSTED-" + suffix, BigDecimal.ONE, DATE, "Record-only return");
        procurement.reverseSupplierReturn(ADMIN, entityId, unpostedReturnId,
                "REV-UNPOSTED-" + suffix, DATE.plusDays(1), "Record-only reversal");
        SupplierReturn reversed = procurement.supplierReturn(ADMIN, entityId, unpostedReturnId);
        assertEquals("REVERSED", reversed.status());
        assertFalse(reversed.financiallyPosted());
        assertThrows(IllegalArgumentException.class,
                () -> procurement.markSupplierReturnFinanciallyPosted(ADMIN, entityId, unpostedReturnId));
        assertEquals(new BigDecimal("2.000000"), procurement.purchaseOrder(ADMIN, entityId, orderId)
                .lines().getFirst().returnedQuantity());
    }

    private long acknowledgedOrder(String reference) {
        long orderId = procurement.createPurchaseOrder(ADMIN, entityId, reference, supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("4"), unitCode,
                        new BigDecimal("40.00"), "Supplier-return independent QA")));
        procurement.submitPurchaseOrder(ADMIN, entityId, orderId);
        procurement.approvePurchaseOrder(approver, entityId, orderId, "Approved for QA return");
        procurement.acknowledgePurchaseOrder(ADMIN, entityId, orderId, "ACK-" + suffix, DATE);
        return orderId;
    }

    private long recordedReceipt(long orderId, String sourceKey, String reference) {
        return procurement.recordReceipt(ADMIN, entityId, orderId, sourceKey, reference, DATE,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), unitCode, null, null)));
    }
}
