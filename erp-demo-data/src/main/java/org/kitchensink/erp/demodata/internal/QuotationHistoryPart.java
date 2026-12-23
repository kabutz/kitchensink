// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.loader.QuotationLoaderService;

/** Adds historical quotation lifecycles for one demo company through public owner-module operations. */
public final class QuotationHistoryPart implements DemoPart {
    private static final String[] COMPANY_CODES = {"DEMO-MFG", "DEMO-WHOLESALE", "DEMO-RETAIL"};
    private static final String[] SHORT_CODES = {"MFG", "WHL", "RTL"};
    private static final String CUSTOMER_REFERENCE = "DEMO-CUST-3";
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal UNIT_COST = new BigDecimal("12.50");

    private final int companyIndex;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final QuotationService quotations;
    private final QuotationLoaderService quotationLoader;

    /** Creates the quotation-history part for one of the three demo companies.
     * @param companyIndex zero-based company index: 0 manufacturing, 1 wholesale, 2 retail
     * @param platform entity owner
     * @param crm customer and credit-status owner
     * @param catalog active SKU owner
     * @param pricing active trade price-book owner
     * @param quotations lifecycle, expiry and conversion operations
     * @param quotationLoader restricted historical quotation operations
     */
    public QuotationHistoryPart(int companyIndex, PlatformService platform, CrmService crm, CatalogService catalog,
                                PricingService pricing, QuotationService quotations,
                                QuotationLoaderService quotationLoader) {
        if (companyIndex < 0 || companyIndex >= COMPANY_CODES.length) {
            throw new IllegalArgumentException("Unknown demo company index: " + companyIndex);
        }
        this.companyIndex = companyIndex;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.quotations = quotations;
        this.quotationLoader = quotationLoader;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "QUOTATION-HISTORY-" + COMPANY_CODES[companyIndex];
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Historical quotations for " + COMPANY_CODES[companyIndex];
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        String companyCode = COMPANY_CODES[companyIndex];
        LegalEntity entity = platform.legalEntities(actor).stream().filter(row -> row.code().equals(companyCode))
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo entity is missing: " + companyCode));
        CrmAccount customer = customer(actor, entity.id());
        if (customer.creditStatus() != CreditStatus.APPROVED) {
            throw new IllegalStateException("Historical quotations require approved demo customer credit: "
                    + customer.reference());
        }
        PricingPriceBook book = tradeBook(actor, entity.id());
        CatalogSku sku = sink(actor, entity.id());
        LocalDate createdOn = context.endDate().minusDays(45);
        LocalDate openValidity = context.endDate().plusDays(30);
        List<QuotationLineRequest> lines = List.of(new QuotationLineRequest("STANDARD",
                "Historical standard sink", sku.id(), ONE, sku.unitCode(), false, 14, UNIT_COST));
        String prefix = "DEMO-QUOTE-HISTORY-" + SHORT_CODES[companyIndex] + "-";

        create(actor, entity.id(), customer.id(), book.id(), prefix + "OPEN-DRAFT", createdOn, openValidity, lines);

        long submitted = create(actor, entity.id(), customer.id(), book.id(), prefix + "OPEN-SUBMITTED", createdOn,
                openValidity, lines);
        quotationLoader.submitRevisionAsOf(actor, entity.id(), submitted, 1, createdOn.plusDays(1));

        long accepted = create(actor, entity.id(), customer.id(), book.id(), prefix + "ACCEPTED", createdOn,
                openValidity, lines);
        quotationLoader.submitRevisionAsOf(actor, entity.id(), accepted, 1, createdOn.plusDays(1));
        quotationLoader.approveRevisionAsOf(actor, entity.id(), accepted, 1, createdOn.plusDays(2), "");
        quotationLoader.acceptRevisionAsOf(actor, entity.id(), accepted, 1, createdOn.plusDays(3), "STANDARD",
                List.of());
        quotations.recordConversion(actor, entity.id(), accepted, prefix + "ACCEPTED-CONV",
                List.of(new QuotationConversionLineRequest(1, ONE)));

        LocalDate expiredValidity = createdOn.plusDays(30);
        long expired = create(actor, entity.id(), customer.id(), book.id(), prefix + "EXPIRED", createdOn,
                expiredValidity, lines);
        quotationLoader.submitRevisionAsOf(actor, entity.id(), expired, 1, createdOn.plusDays(1));
        quotationLoader.approveRevisionAsOf(actor, entity.id(), expired, 1, createdOn.plusDays(2), "");
        quotations.expireRevision(actor, entity.id(), expired, 1, expiredValidity.plusDays(1));

        long rejected = create(actor, entity.id(), customer.id(), book.id(), prefix + "REJECTED", createdOn,
                openValidity, lines);
        quotationLoader.submitRevisionAsOf(actor, entity.id(), rejected, 1, createdOn.plusDays(1));
        quotationLoader.rejectRevisionAsOf(actor, entity.id(), rejected, 1, createdOn.plusDays(2),
                "Fictional customer requested a different configuration.");

        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 5);
    }

    private long create(Actor actor, long entityId, long customerId, long priceBookId, String reference,
                        LocalDate createdOn, LocalDate validThrough, List<QuotationLineRequest> lines) {
        return quotationLoader.createQuoteAsOf(actor, entityId, reference, customerId, createdOn, validThrough,
                priceBookId, "GB", "STANDARD", lines);
    }

    private CrmAccount customer(Actor actor, long entityId) {
        for (int pageNumber = 0; ; pageNumber++) {
            var page = crm.searchAccounts(actor, entityId, CUSTOMER_REFERENCE, pageNumber, 100);
            var match = page.entries().stream().filter(account -> account.reference().equals(CUSTOMER_REFERENCE))
                    .filter(account -> account.customerIdentifier() != null).findFirst();
            if (match.isPresent()) return match.get();
            if (!page.hasNext()) break;
        }
        throw new IllegalStateException("Demo customer " + CUSTOMER_REFERENCE + " is missing.");
    }

    private PricingPriceBook tradeBook(Actor actor, long entityId) {
        return pricing.searchPriceBooks(actor, entityId, "DEMO-TRADE", PricingChannel.WHOLESALE,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(book -> book.code().equals("DEMO-TRADE")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Active trade book is missing."));
    }

    private CatalogSku sink(Actor actor, long entityId) {
        return catalog.searchSkus(actor, entityId, "DEMO-SKU-00001", null, null,
                        CatalogLifecycle.ACTIVE, null, 0, 10).entries().stream()
                .filter(sku -> sku.sku().equals("DEMO-SKU-00001")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Active demo SKU DEMO-SKU-00001 is missing."));
    }
}