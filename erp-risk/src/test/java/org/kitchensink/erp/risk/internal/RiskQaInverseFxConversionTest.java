// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.CustomerCreditExposure;
import org.kitchensink.erp.risk.api.FxSensitivity;
import org.kitchensink.erp.risk.api.RiskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks as-of inverse FX conversion for customer exposure and sensitivity. */
@SpringBootTest(classes = RiskTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:risk_qa_inverse_fx;DB_CLOSE_DELAY=-1",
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
                + "classpath:META-INF/kitchensink/treasury/db/migration,"
                + "classpath:META-INF/kitchensink/risk/db/migration"
})
@Transactional
@Rollback
class RiskQaInverseFxConversionTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate INVOICE_DATE = LocalDate.of(2030, 6, 15);
    private static final LocalDate FX_AS_OF = LocalDate.of(2023, 6, 1);
    private static final String TAX_CATEGORY = "QA-RISK-VAT20";

    @Autowired private RiskService risk;
    @Autowired private ReceivablesService receivables;
    @Autowired private PricingService pricing;
    @Autowired private CrmService crm;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    private long customerId;

    /** Creates approved customer and invoice fixtures, then provides only an eligible inverse quote. */
    @BeforeEach
    void setUp() {
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        customerId = crm.createAccount(ADMIN, 1, "QA-RISK-FX-CUSTOMER", "QA inverse FX customer",
                AccountType.ORGANIZATION, null, "QA-RISK-FX-REFERENCE", null);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        pricing.createTaxCategory(ADMIN, 1, TAX_CATEGORY, "QA exclusive 20 percent VAT");
        pricing.createTaxRule(ADMIN, 1, TAX_CATEGORY, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        receivables.configurePaymentTerms(ADMIN, 1, 30);
        pricing.setFxRate(ADMIN, 1, "EUR", "USD", LocalDate.of(2023, 1, 1), new BigDecimal("0.800000"));
        pricing.setFxRate(ADMIN, 1, "EUR", "USD", FX_AS_OF.plusDays(1), new BigDecimal("0.500000"));
    }

    /** Converts at the latest inverse quote not later than asOf, not a future or direct default quote. */
    @Test
    void usesLatestEligibleInverseQuoteForExposureAndFxSensitivity() {
        long invoiceId = receivables.createManualInvoice(ADMIN, 1, "QA-RISK-FX-INVOICE",
                "QA-RISK-FX-INVOICE-KEY", customerId, "USD", INVOICE_DATE, "US",
                List.of(new ManualInvoiceLineRequest(null, "QA USD invoice", BigDecimal.ONE,
                        new BigDecimal("100.00"), TAX_CATEGORY)));
        String functionalCurrency = platform.legalEntity(ADMIN, 1).currency();
        jdbc.update("UPDATE receivables_invoice SET currency = ? WHERE entity_id = 1 AND id = ?",
                functionalCurrency, invoiceId);
        receivables.postInvoice(ADMIN, 1, invoiceId);
        jdbc.update("UPDATE receivables_invoice SET currency = 'USD' WHERE entity_id = 1 AND id = ?",
                invoiceId);
        assertEquals(new BigDecimal("120.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());

        CustomerCreditExposure exposure = risk.exposure(VIEWER, 1, customerId, FX_AS_OF);
        FxSensitivity sensitivity = risk.fxSensitivity(VIEWER, 1, FX_AS_OF, new BigDecimal("10.00"));

        // EUR/USD 0.800000 means USD 120.00 / 0.800000 = EUR 150.00; 10% is EUR 15.00.
        assertEquals(new BigDecimal("150.00"), exposure.openArFunctional());
        assertEquals(new BigDecimal("150.00"), exposure.exposureFunctional());
        assertFalse(exposure.missingFx());
        assertTrue(exposure.missingFxCurrencies().isEmpty());
        assertEquals(new BigDecimal("150.00"), sensitivity.openForeignArFunctional());
        assertEquals(new BigDecimal("0.00"), sensitivity.openForeignApFunctional());
        assertEquals(new BigDecimal("15.00"), sensitivity.pnlSensitivity());
        assertFalse(sensitivity.missingFx());
        assertTrue(sensitivity.missingFxCurrencies().isEmpty());
        assertEquals("EUR", sensitivity.functionalCurrency());
        assertEquals(FX_AS_OF, sensitivity.asOf());
    }
}