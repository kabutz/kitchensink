// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.SupplierCatalogItem;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;

/** Creates per-company risk, incident and approval examples through their owning modules' public operations. */
public final class RiskContentPart implements DemoPart {
    private static final String[] COMPANY_CODES = {"DEMO-MFG", "DEMO-WHOLESALE", "DEMO-RETAIL"};
    private static final String[] SHORT_CODES = {"MFG", "WHL", "RTL"};
    private static final List<BigDecimal> EXPENSE_AMOUNTS = List.of(new BigDecimal("11000.00"),
            new BigDecimal("12500.00"));

    private final int companyIndex;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final ProcurementService procurement;
    private final SalesService sales;
    private final PayablesService payables;
    private final RiskService risk;

    /** Creates the content part for one of the three demo companies. */
    public RiskContentPart(int companyIndex, PlatformService platform, CrmService crm, CatalogService catalog,
                           PricingService pricing, ProcurementService procurement, SalesService sales,
                           PayablesService payables, RiskService risk) {
        if (companyIndex < 0 || companyIndex >= COMPANY_CODES.length) {
            throw new IllegalArgumentException("Unknown demo company index: " + companyIndex);
        }
        this.companyIndex = companyIndex;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.procurement = procurement;
        this.sales = sales;
        this.payables = payables;
        this.risk = risk;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "RISK-APPROVALS-" + COMPANY_CODES[companyIndex];
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Risks and pending approvals for " + COMPANY_CODES[companyIndex];
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(row -> row.code().equals(COMPANY_CODES[companyIndex])).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo entity is missing: " + COMPANY_CODES[companyIndex]));
        CrmAccount supplier = account(actor, entity.id(), "DEMO-SUP-1", true);
        SupplierCatalogItem supplierItem = supplierItem(actor, entity.id(), supplier.id());

        int riskRecords = createRisksAndIncidents(actor, entity.id(), context);
        int invoiceCount = createPendingInvoices(actor, entity, supplier, context);
        int purchaseOrderCount = createPendingPurchaseOrders(actor, entity, supplier, supplierItem, context);
        createCreditHeldOrder(actor, entity, context);

        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, purchaseOrderCount, 1,
                0, 0, riskRecords + invoiceCount);
    }

    private int createRisksAndIncidents(Actor actor, long entityId, DemoLoadContext context) {
        String code = SHORT_CODES[companyIndex];
        long supplyRisk = risk.createRiskItem(actor, entityId, "SUPPLIER", "DEMO-RISK-SUPPLY-" + code,
                "A key supplier's delivery lead time has increased; monitor the next replenishment.", 4, 3);
        risk.submitRiskItem(actor, entityId, supplyRisk);
        long inspectionRisk = risk.createRiskItem(actor, entityId, "OPERATIONS", "DEMO-RISK-INSPECTION-" + code,
                "An incoming inspection has identified a quality concern requiring routine monitoring.", 2, 4);
        risk.submitRiskItem(actor, entityId, inspectionRisk);
        risk.acceptRiskItem(actor, entityId, inspectionRisk, "Accepted for monitored review during the next delivery.");

        risk.createIncident(actor, entityId, supplyRisk, "DEMO-RISK-INC-LOW-" + code,
                "A fictional supplier delivery arrived later than its agreed lead time.", 2,
                context.endDate().minusDays(21));
        risk.createIncident(actor, entityId, inspectionRisk, "DEMO-RISK-INC-HIGH-" + code,
                "A fictional incoming inspection found a batch requiring additional checks.", 4,
                context.endDate().minusDays(5));
        return 4;
    }

    private int createPendingInvoices(Actor actor, LegalEntity entity, CrmAccount supplier,
                                      DemoLoadContext context) {
        String code = SHORT_CODES[companyIndex];
        for (int index = 0; index < EXPENSE_AMOUNTS.size(); index++) {
            String reference = "DEMO-AP-APPROVAL-" + code + "-" + (index + 1);
            long invoiceId = payables.createExpenseInvoice(actor, entity.id(), reference,
                    reference + "-KEY", supplier.id(), context.endDate(), reference + "-SUPPLIER",
                    entity.currency(), "Fictional supplier service awaiting review",
                    List.of(new ExpenseLineRequest("Equipment reliability service", EXPENSE_AMOUNTS.get(index),
                            "DEMO-STANDARD")));
            payables.submitForApproval(actor, entity.id(), invoiceId, null);
            if (payables.invoice(actor, entity.id(), invoiceId).status() != PayableInvoiceStatus.PENDING_APPROVAL) {
                throw new IllegalStateException("Demo supplier invoice did not remain pending approval: " + reference);
            }
        }
        return EXPENSE_AMOUNTS.size();
    }

    private int createPendingPurchaseOrders(Actor actor, LegalEntity entity, CrmAccount supplier,
                                            SupplierCatalogItem item, DemoLoadContext context) {
        String code = SHORT_CODES[companyIndex];
        for (int index = 1; index <= 2; index++) {
            String reference = "DEMO-PO-APPROVAL-" + code + "-" + index;
            long orderId = procurement.createPurchaseOrder(actor, entity.id(), reference, supplier.id(),
                    entity.currency(), context.endDate(), List.of(new PurchaseOrderLineRequest(item.skuId(),
                            BigDecimal.ONE, item.unitCode(), item.unitPrice(), "Fictional contingency replenishment")));
            procurement.submitPurchaseOrder(actor, entity.id(), orderId);
            if (!"SUBMITTED".equals(procurement.purchaseOrder(actor, entity.id(), orderId).status())) {
                throw new IllegalStateException("Demo purchase order did not remain submitted: " + reference);
            }
        }
        return 2;
    }

    private void createCreditHeldOrder(Actor actor, LegalEntity entity, DemoLoadContext context) {
        String code = SHORT_CODES[companyIndex];
        CrmAccount customer = account(actor, entity.id(), "DEMO-CUST-1", false);
        if (customer.creditStatus() != CreditStatus.ON_HOLD) {
            crm.setCreditStatus(actor, entity.id(), customer.id(), CreditStatus.ON_HOLD);
        }
        PricingChannel channel = companyIndex == 2 ? PricingChannel.B2C : PricingChannel.WHOLESALE;
        String priceBookCode = companyIndex == 2 ? "DEMO-RETAIL" : "DEMO-TRADE";
        PricingPriceBook priceBook = pricing.searchPriceBooks(actor, entity.id(), priceBookCode, channel,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(candidate -> candidate.code().equals(priceBookCode)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Active demo price book is missing: " + priceBookCode));
        CatalogSku sku = catalog.searchSkus(actor, entity.id(), "DEMO-SKU-00001", null, null,
                        CatalogLifecycle.ACTIVE, null, 0, 10).entries().stream()
                .filter(candidate -> candidate.sku().equals("DEMO-SKU-00001")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Active demo SKU DEMO-SKU-00001 is missing."));
        String reference = "DEMO-SO-APPROVAL-" + code;
        long orderId = sales.createOrder(actor, entity.id(), reference, customer.id(), priceBook.id(),
                context.endDate(), "GB", List.of(new SalesOrderLineRequest(sku.id(), BigDecimal.ONE, null, null)));
        sales.submitOrder(actor, entity.id(), orderId);
        if (sales.order(actor, entity.id(), orderId).status() != SalesOrderStatus.ON_HOLD) {
            throw new IllegalStateException("Demo sales order did not remain on credit hold: " + reference);
        }
    }

    private CrmAccount account(Actor actor, long entityId, String reference, boolean supplier) {
        for (int pageNumber = 0; ; pageNumber++) {
            var page = crm.searchAccounts(actor, entityId, reference, pageNumber, 100);
            var matches = page.entries().stream()
                    .filter(candidate -> candidate.reference().equals(reference))
                    .filter(candidate -> supplier ? candidate.supplierIdentifier() != null
                            : candidate.customerIdentifier() != null)
                    .findFirst();
            if (matches.isPresent()) return matches.get();
            if (!page.hasNext()) break;
        }
        throw new IllegalStateException("Demo account is missing: " + reference);
    }

    private SupplierCatalogItem supplierItem(Actor actor, long entityId, long supplierId) {
        return procurement.searchSupplierCatalog(actor, entityId, "DEMO-SUP-SINK", supplierId, 0, 10).entries()
                .stream().filter(item -> item.supplierItemCode().equals("DEMO-SUP-SINK")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo supplier catalog item DEMO-SUP-SINK is missing."));
    }
}