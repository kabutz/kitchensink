// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Verifies dunning transaction rollback, retry recovery and entity-key isolation.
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
    private JdbcTemplate jdbc;
    @MockitoSpyBean
    private PlatformService platform;

    @Test
    void failedAuditRollsBackRunAndSameKeyRetryRecovers() {
        String sourceKey = "AR-DUN-RECOVERY";
        assertThrows(SecurityException.class,
                () -> receivables.runDunningSimulation(VIEWER, 1, DATE, sourceKey));
        int auditCountBeforeFailure = jdbc.queryForObject(
                "SELECT COUNT(*) FROM organization_audit", Integer.class);
        failNextDunningAudit();

        assertThrows(DataIntegrityViolationException.class,
                () -> receivables.runDunningSimulation(ADMIN, 1, DATE, sourceKey));
        assertEquals(0, countRuns(1, sourceKey));
        assertEquals(auditCountBeforeFailure, jdbc.queryForObject(
                "SELECT COUNT(*) FROM organization_audit", Integer.class));

        long runId = receivables.runDunningSimulation(ADMIN, 1, DATE, sourceKey);
        assertEquals(1, countRuns(1, sourceKey));
        assertEquals(runId, receivables.runDunningSimulation(ADMIN, 1, DATE, sourceKey));
        var persisted = receivables.dunningRun(VIEWER, 1, runId);
        assertEquals(runId, persisted.id());
        assertEquals(0, persisted.noticeCount());
        assertEquals(0, persisted.notices().size());
    }

    private int countRuns(long entityId, String sourceKey) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM receivables_dunning_run "
                + "WHERE entity_id = ? AND source_key = ?", Integer.class, entityId, sourceKey);
    }

    private void failNextDunningAudit() {
        doThrow(new DataIntegrityViolationException("Injected late dunning audit failure"))
                .doCallRealMethod()
                .when(platform)
                .recordAuditEvent(eq(ADMIN), startsWith("Receivables dunning simulation run "));
    }
}
