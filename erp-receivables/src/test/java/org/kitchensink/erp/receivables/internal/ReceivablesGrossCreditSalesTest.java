// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableGrossCreditSalesAggregate;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests gross posted customer-document totals using only Receivables, Accounting, Platform and CRM APIs. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_gross_credit_sales;DB_CLOSE_DELAY=-1",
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
                + "classpath:META-INF/kitchensink/receivables/db/migration"
})
@Transactional
@Rollback
class ReceivablesGrossCreditSalesTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private PricingService pricing;

    private String suffix;
    private long accountId;
    private String taxCategory;

    /** Creates the customer, fiscal period, tax rule and disposal-clearing mapping used by the scenarios. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        accountId = customer(1, "GROSS-" + suffix);
        taxCategory = "VAT20-GROSS-" + suffix;
        createTaxRule(1, taxCategory);
        receivables.configurePaymentTerms(ADMIN, 1, 30);
        ensureDisposalClearingAccount();
    }

    /** Uses invoice and credit document dates, excludes asset disposals, and ignores settlement/open balance. */
    @Test
    void aggregatesPostedGrossDocumentsByTheirOwnInclusiveDates() {
        LocalDate fromDate = LocalDate.of(2030, 7, 1);
        LocalDate toDate = LocalDate.of(2030, 7, 31);
        long paidInvoice = postedManualInvoice(1, accountId, taxCategory, "EUR", "PAID", fromDate,
                new BigDecimal("100.00"));
        long subscriptionInvoice = postedSubscriptionInvoice(1, accountId, taxCategory, "EUR", "SUBSCRIPTION",
                toDate, new BigDecimal("50.00"));
        long oldInvoice = postedManualInvoice(1, accountId, taxCategory, "EUR", "OLD", DATE,
                new BigDecimal("10.00"));
        long startCredit = postCreditNote(1, oldInvoice, "START", fromDate, new BigDecimal("0.5"));
        long endCredit = postCreditNote(1, subscriptionInvoice, "END", toDate, new BigDecimal("0.5"));
        long afterCredit = postCreditNote(1, oldInvoice, "AFTER", toDate.plusDays(1), new BigDecimal("0.5"));
        long draftCredit = receivables.createCreditNote(ADMIN, 1, "AR-GROSS-DRAFT-" + suffix,
                "AR-GROSS-DRAFT-KEY-" + suffix, paidInvoice, fromDate.plusDays(10),
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("0.1"))));
        long draftInvoice = receivables.createManualInvoice(ADMIN, 1, "AR-GROSS-DRAFT-INV-" + suffix,
                "AR-GROSS-DRAFT-INV-KEY-" + suffix, accountId, "EUR", fromDate.plusDays(5), "DE",
                List.of(new ManualInvoiceLineRequest(null, "Unposted service", BigDecimal.ONE,
                        new BigDecimal("80.00"), taxCategory)));
        long cancelledInvoice = receivables.createManualInvoice(ADMIN, 1, "AR-GROSS-CANCEL-INV-" + suffix,
                "AR-GROSS-CANCEL-INV-KEY-" + suffix, accountId, "EUR", fromDate.plusDays(6), "DE",
                List.of(new ManualInvoiceLineRequest(null, "Cancelled service", BigDecimal.ONE,
                        new BigDecimal("70.00"), taxCategory)));
        receivables.cancelDraft(ADMIN, 1, cancelledInvoice, "Cancelled before posting");
        long disposalInvoice = receivables.createAssetDisposalReceivable(ADMIN, 1,
                "AR-GROSS-DISPOSAL-" + suffix, "AR-GROSS-DISPOSAL-KEY-" + suffix,
                7000L + Long.parseLong(suffix), "BUYER-DISPOSAL-" + suffix, accountId,
                new BigDecimal("100.00"), "EUR", fromDate, taxCategory);
        receivables.postAssetDisposalReceivable(ADMIN, 1, disposalInvoice);

        var beforePayment = receivables.aggregatePostedGrossCreditSales(ADMIN, 1, fromDate, toDate);
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-GROSS-PAY-" + suffix,
                "AR-GROSS-PAY-KEY-" + suffix, accountId, new BigDecimal("120.00"), "EUR", toDate.plusDays(2));
        receivables.allocatePayment(ADMIN, 1, paymentId, paidInvoice, new BigDecimal("120.00"));
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, paidInvoice).openBalance());

        var july = receivables.aggregatePostedGrossCreditSales(VIEWER, 1, fromDate, toDate);
        assertEquals(beforePayment, july);
        assertEquals(1, july.entityId());
        assertEquals(fromDate, july.fromDate());
        assertEquals(toDate, july.toDate());
        assertEquals("EUR", july.currency());
        assertEquals(2, july.postedInvoiceCount());
        assertEquals(new BigDecimal("180.00"), july.postedInvoiceGrossAmount());
        assertEquals(2, july.postedCreditNoteCount());
        assertEquals(new BigDecimal("36.00"), july.postedCreditNoteGrossAmount());
        assertEquals(new BigDecimal("144.00"), july.grossCreditSalesAmount());

        var firstDay = receivables.aggregatePostedGrossCreditSales(ADMIN, 1, fromDate, fromDate);
        assertEquals(1, firstDay.postedInvoiceCount());
        assertEquals(new BigDecimal("120.00"), firstDay.postedInvoiceGrossAmount());
        assertEquals(1, firstDay.postedCreditNoteCount());
        assertEquals(new BigDecimal("6.00"), firstDay.postedCreditNoteGrossAmount());
        assertEquals(new BigDecimal("114.00"), firstDay.grossCreditSalesAmount());

        var creditOnly = receivables.aggregatePostedGrossCreditSales(ADMIN, 1,
                toDate.plusDays(1), toDate.plusDays(31));
        assertEquals(0, creditOnly.postedInvoiceCount());
        assertEquals(new BigDecimal("0.00"), creditOnly.postedInvoiceGrossAmount());
        assertEquals(1, creditOnly.postedCreditNoteCount());
        assertEquals(new BigDecimal("6.00"), creditOnly.postedCreditNoteGrossAmount());
        assertEquals(new BigDecimal("-6.00"), creditOnly.grossCreditSalesAmount());

        var empty = receivables.aggregatePostedGrossCreditSales(ADMIN, 1,
                LocalDate.of(2031, 1, 1), LocalDate.of(2031, 1, 31));
        assertEquals(0, empty.postedInvoiceCount());
        assertEquals(new BigDecimal("0.00"), empty.postedInvoiceGrossAmount());
        assertEquals(0, empty.postedCreditNoteCount());
        assertEquals(new BigDecimal("0.00"), empty.postedCreditNoteGrossAmount());
        assertEquals(new BigDecimal("0.00"), empty.grossCreditSalesAmount());
        assertTrue(draftCredit > 0);
        assertTrue(draftInvoice > 0);
        assertTrue(disposalInvoice > 0);
        assertTrue(startCredit > 0);
        assertTrue(endCredit > 0);
        assertTrue(afterCredit > 0);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.aggregatePostedGrossCreditSales(ADMIN, 1, toDate, fromDate));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.aggregatePostedGrossCreditSales(ADMIN, 1, null, toDate));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.aggregatePostedGrossCreditSales(VIEWER, Long.MAX_VALUE, fromDate, toDate));
    }

    /** Uses only public module APIs to set up a second functional-currency entity for isolation checks. */
    @Test
    void aggregateIsScopedToTheAuthorizedEntityAndFunctionalCurrency() {
        LocalDate fromDate = LocalDate.of(2030, 7, 1);
        LocalDate toDate = LocalDate.of(2030, 7, 31);
        long otherEntityId = createOtherEntity();
        long otherCustomerId = customer(otherEntityId, "OTHER-" + suffix);
        String otherTaxCategory = "VAT20-OTHER-" + suffix;
        createTaxRule(otherEntityId, otherTaxCategory);
        long invoiceId = postedManualInvoice(otherEntityId, otherCustomerId, otherTaxCategory, "USD",
                "OTHER-INVOICE", fromDate, new BigDecimal("100.00"));
        postCreditNote(otherEntityId, invoiceId, "OTHER-CREDIT", toDate, new BigDecimal("0.5"));

        var other = receivables.aggregatePostedGrossCreditSales(VIEWER, otherEntityId, fromDate, toDate);
        assertEquals(otherEntityId, other.entityId());
        assertEquals("USD", other.currency());
        assertEquals(1, other.postedInvoiceCount());
        assertEquals(new BigDecimal("120.00"), other.postedInvoiceGrossAmount());
        assertEquals(1, other.postedCreditNoteCount());
        assertEquals(new BigDecimal("60.00"), other.postedCreditNoteGrossAmount());
        assertEquals(new BigDecimal("60.00"), other.grossCreditSalesAmount());

        var originalEntity = receivables.aggregatePostedGrossCreditSales(VIEWER, 1, fromDate, toDate);
        assertEquals("EUR", originalEntity.currency());
        assertEquals(0, originalEntity.postedInvoiceCount());
        assertEquals(0, originalEntity.postedCreditNoteCount());
    }

    /** Creates and posts one manual customer invoice in the supplied entity and currency. */
    private long postedManualInvoice(long entityId, long customerId, String category, String currency,
                                     String token, LocalDate invoiceDate, BigDecimal netAmount) {
        long invoiceId = receivables.createManualInvoice(ADMIN, entityId,
                "AR-GROSS-INV-" + token + "-" + suffix, "AR-GROSS-INV-KEY-" + token + "-" + suffix,
                customerId, currency, invoiceDate, "DE", List.of(new ManualInvoiceLineRequest(null,
                        "Gross aggregate invoice " + token, BigDecimal.ONE, netAmount, category)));
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        return invoiceId;
    }

    /** Creates and posts one Subscription-sourced customer invoice. */
    private long postedSubscriptionInvoice(long entityId, long customerId, String category, String currency,
                                           String token, LocalDate invoiceDate, BigDecimal netAmount) {
        long invoiceId = receivables.createSubscriptionInvoice(ADMIN, entityId,
                "AR-GROSS-SUB-" + token + "-" + suffix, "AR-GROSS-SUB-KEY-" + token + "-" + suffix,
                customerId, currency, invoiceDate, "DE", List.of(new ManualInvoiceLineRequest(null,
                        "Gross aggregate subscription " + token, BigDecimal.ONE, netAmount, category)));
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        return invoiceId;
    }

    /** Creates and posts a partial credit to exercise its independent document date. */
    private long postCreditNote(long entityId, long invoiceId, String token,
                                LocalDate creditDate, BigDecimal quantity) {
        long creditId = receivables.createCreditNote(ADMIN, entityId,
                "AR-GROSS-CREDIT-" + token + "-" + suffix, "AR-GROSS-CREDIT-KEY-" + token + "-" + suffix,
                invoiceId, creditDate, List.of(new ReceivableCreditLineRequest(1, quantity)));
        receivables.postCreditNote(ADMIN, entityId, creditId);
        return creditId;
    }

    /** Creates a customer with approved credit status through CRM's public contract. */
    private long customer(long entityId, String token) {
        long customerId = crm.createAccount(ADMIN, entityId, "AR-GROSS-CUST-" + token,
                "Gross aggregate customer " + token, AccountType.ORGANIZATION, null,
                "AR-GROSS-CUSTOMER-" + token, null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);
        return customerId;
    }

    /** Creates a date-effective exclusive 20 percent tax rule for the supplied entity. */
    private void createTaxRule(long entityId, String category) {
        pricing.createTaxCategory(ADMIN, entityId, category, "Gross aggregate VAT " + category);
        pricing.createTaxRule(ADMIN, entityId, category, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
    }

    /** Creates a USD legal entity with its minimum public Accounting mappings. */
    private long createOtherEntity() {
        String code = "AR-GROSS-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, code, "Gross aggregate USD entity " + suffix, "USD");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(code)).findFirst().orElseThrow().id();
        if (platform.fiscalPeriods(ADMIN, entityId).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, entityId, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        long ar = accounting.createAccount(ADMIN, entityId, "RGAR" + suffix, "Accounts receivable",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long revenue = accounting.createAccount(ADMIN, entityId, "RGREV" + suffix, "Revenue",
                org.kitchensink.erp.accounting.api.AccountType.REVENUE, null);
        long vat = accounting.createAccount(ADMIN, entityId, "RGVAT" + suffix, "Output VAT",
                org.kitchensink.erp.accounting.api.AccountType.LIABILITY, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_RECEIVABLE, ar);
        accounting.mapAccount(ADMIN, entityId, AccountRole.REVENUE, revenue);
        accounting.mapAccount(ADMIN, entityId, AccountRole.OUTPUT_VAT, vat);
        return entityId;
    }

    /** Ensures disposal posting has its explicitly mapped clearing account using Accounting's public API. */
    private void ensureDisposalClearingAccount() {
        try {
            accounting.requireMappedAccount(ADMIN, 1, AccountRole.ASSET_DISPOSAL_CLEARING);
        } catch (IllegalArgumentException exception) {
            long account = accounting.createAccount(ADMIN, 1, "DSP" + suffix, "Asset disposal clearing",
                    org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
            accounting.mapAccount(ADMIN, 1, AccountRole.ASSET_DISPOSAL_CLEARING, account);
        }
    }
}
