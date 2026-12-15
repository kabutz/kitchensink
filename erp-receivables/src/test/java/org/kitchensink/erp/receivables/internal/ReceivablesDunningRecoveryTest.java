// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.DunningLevel;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Verifies populated dunning rollback, retry recovery and balance preservation.
 */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_dunning_recovery;DB_CLOSE_DELAY=-1",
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
class ReceivablesDunningRecoveryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired
    private ReceivablesService receivables;
    @Autowired
    private CrmService crm;
    @Autowired
    private PricingService pricing;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoSpyBean
    private PlatformService platform;

    @Test
    void failedAuditRollsBackRunAndSameKeyRetryRecovers() {
        String sourceKey = "AR-DUN-RECOVERY";
        long invoiceId = postedOverdueInvoice();
        BigDecimal openBalance = new BigDecimal("120.00");
        assertEquals(openBalance, receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertThrows(SecurityException.class,
                () -> receivables.runDunningSimulation(VIEWER, 1, DATE, sourceKey));
        int auditCountBeforeFailure = jdbc.queryForObject(
                "SELECT COUNT(*) FROM organization_audit", Integer.class);
        int noticeCountBeforeFailure = countNotices(1, sourceKey);
        failNextDunningAudit();

        assertThrows(DataIntegrityViolationException.class,
                () -> receivables.runDunningSimulation(ADMIN, 1, DATE, sourceKey));
        assertEquals(0, countRuns(1, sourceKey));
        assertEquals(noticeCountBeforeFailure, countNotices(1, sourceKey));
        assertEquals(auditCountBeforeFailure, jdbc.queryForObject(
                "SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertEquals(openBalance, receivables.invoice(VIEWER, 1, invoiceId).openBalance());

        long runId = receivables.runDunningSimulation(ADMIN, 1, DATE, sourceKey);
        assertEquals(1, countRuns(1, sourceKey));
        assertEquals(1, countNotices(1, sourceKey));
        assertEquals(runId, receivables.runDunningSimulation(ADMIN, 1, DATE, sourceKey));
        var persisted = receivables.dunningRun(VIEWER, 1, runId);
        assertEquals(runId, persisted.id());
        assertEquals(1, persisted.noticeCount());
        assertEquals(1, persisted.notices().size());
        assertEquals(invoiceId, persisted.notices().getFirst().invoiceId());
        assertEquals(DunningLevel.L1, persisted.notices().getFirst().level());
        assertEquals(openBalance, persisted.notices().getFirst().openBalance());
        assertEquals(openBalance, receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(1, countNotices(1, sourceKey));
    }

    private long postedOverdueInvoice() {
        if (platform.fiscalPeriods(ADMIN, 1).stream()
                .noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        long accountId = crm.createAccount(ADMIN, 1, "AR-DUN-RECOVERY-CUSTOMER",
                "Dunning recovery customer", AccountType.ORGANIZATION, null,
                "AR-DUN-RECOVERY-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        String taxCategory = "AR-DUN-RECOVERY-VAT";
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Dunning recovery VAT");
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        receivables.configurePaymentTerms(ADMIN, 1, 0);
        long invoiceId = receivables.createManualInvoice(ADMIN, 1, "AR-DUN-RECOVERY-INVOICE",
                "AR-DUN-RECOVERY-INVOICE-KEY", accountId, "EUR", DATE.minusDays(10), "DE",
                List.of(new ManualInvoiceLineRequest(null, "Recovery test item", BigDecimal.ONE,
                        new BigDecimal("100.00"), taxCategory)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private int countRuns(long entityId, String sourceKey) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM receivables_dunning_run "
                + "WHERE entity_id = ? AND source_key = ?", Integer.class, entityId, sourceKey);
    }

    private int countNotices(long entityId, String sourceKey) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM receivables_dunning_notice n "
                + "JOIN receivables_dunning_run r ON r.entity_id = n.entity_id AND r.id = n.run_id "
                + "WHERE r.entity_id = ? AND r.source_key = ?", Integer.class, entityId, sourceKey);
    }

    private void failNextDunningAudit() {
        doThrow(new DataIntegrityViolationException("Injected late dunning audit failure"))
                .doCallRealMethod()
                .when(platform)
                .recordAuditEvent(eq(ADMIN), startsWith("Receivables dunning simulation run "));
    }
}
