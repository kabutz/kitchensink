// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.CustomerStatement;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Independently checks inclusive leap-day customer statement dates and balances. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_qa_statement_leap_day;DB_CLOSE_DELAY=-1",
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
class ReceivablesQaStatementLeapDayRangeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate FROM = LocalDate.of(2032, 2, 29);
    private static final String TAX_CATEGORY = "QA-AR-VAT20";
    private static final String CUSTOMER_CODE = "QA-AR-STM";

    @Autowired private ReceivablesService receivables;
    @Autowired private CrmService crm;
    @Autowired private PricingService pricing;
    @Autowired private PlatformService platform;
    @Autowired private AccountingService accounting;

    /** A leap-day allocation is included, while invoices on adjacent dates fall outside the range. */
    @Test
    void statementUsesInclusiveLeapDayBoundsAndIndependentRunningBalances() {
        long customerId = crm.createAccount(ADMIN, 1, CUSTOMER_CODE, "QA statement customer",
                AccountType.ORGANIZATION, null, "QA-AR-STATEMENT-REFERENCE", null);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        pricing.createTaxCategory(ADMIN, 1, TAX_CATEGORY, "QA exclusive 20 percent VAT");
        pricing.createTaxRule(ADMIN, 1, TAX_CATEGORY, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY32"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY32", LocalDate.of(2032, 1, 1),
                    LocalDate.of(2032, 12, 31));
        }

        long openingInvoice = createAndPostInvoice(customerId, "QA-STM-OPEN",
                FROM.minusDays(1));
        long futureInvoice = createAndPostInvoice(customerId, "QA-STM-FUTURE",
                FROM.plusDays(1));
        long paymentId = receivables.recordPayment(ADMIN, 1, "QA-STM-PAY",
                "QA-STM-PAY-KEY", customerId, new BigDecimal("70.00"), "EUR", FROM);
        receivables.allocatePayment(ADMIN, 1, paymentId, openingInvoice, new BigDecimal("70.00"));

        CustomerStatement statement = receivables.customerStatement(VIEWER, 1, customerId, FROM, FROM);

        assertEquals("EUR", statement.currency());
        assertEquals(new BigDecimal("120.00"), statement.openingBalance());
        assertEquals(1, statement.lines().size());
        assertEquals(FROM, statement.lines().getFirst().date());
        assertEquals("PAYMENT", statement.lines().getFirst().documentType());
        assertEquals("QA-STM-PAY", statement.lines().getFirst().reference());
        assertEquals(new BigDecimal("70.00"), statement.lines().getFirst().credit());
        assertEquals(new BigDecimal("50.00"), statement.lines().getFirst().runningBalance());
        assertEquals(new BigDecimal("50.00"), statement.closingBalance());
        assertEquals(new BigDecimal("50.00"), accounting.trialBalance(VIEWER, 1, FROM).stream()
                .filter(row -> row.accountCode().equals("1100"))
                .map(row -> row.debitBalance().subtract(row.creditBalance()))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("120.00"), receivables.invoice(VIEWER, 1, futureInvoice).openBalance());
    }

    private long createAndPostInvoice(long customerId, String reference, LocalDate invoiceDate) {
        long invoiceId = receivables.createManualInvoice(ADMIN, 1, reference, reference + "-KEY",
                customerId, "EUR", invoiceDate, "DE",
                List.of(new ManualInvoiceLineRequest(null, "QA statement item", BigDecimal.ONE,
                        new BigDecimal("100.00"), TAX_CATEGORY)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }
}