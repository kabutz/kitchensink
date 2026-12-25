// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.InventoryTurnsStatus;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Verifies both inventory-turns owner reads participate in the report's single read-only snapshot. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_inventory_turns_snapshot;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class ReportingInventoryTurnsSnapshotTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate PERIOD_DATE = LocalDate.of(2028, 1, 2);

    @Autowired
    private ReportingService reporting;

    @Autowired
    private PlatformService platform;

    @Autowired
    private ReportingTestSupportConfiguration.SnapshotGate snapshotGate;

    /** Captures the same read-only REPEATABLE_READ transaction for the Inventory and Accounting source calls. */
    @Test
    void readsOwnerSourcesInsideOneReadOnlyRepeatableReadSnapshot() {
        String code = "RPT-TURNS-SNAPSHOT";
        platform.createLegalEntity(ADMIN, code, "Reporting Turns Snapshot", "EUR");
        LegalEntity entity = platform.legalEntities(ADMIN).stream()
                .filter(candidate -> candidate.code().equals(code)).findFirst().orElseThrow();

        var report = reporting.inventoryTurns(ADMIN, entity.id(), PERIOD_DATE, PERIOD_DATE);

        assertEquals(1, report.periodDays());
        assertEquals(Set.of(InventoryTurnsStatus.UNAVAILABLE), report.statuses());
        assertNull(report.postedCogs());
        assertEquals(0, BigDecimal.ZERO.compareTo(report.averageOnHandInventoryValue()));
        assertTrue(snapshotGate.inventoryReadOnly());
        assertEquals(Connection.TRANSACTION_REPEATABLE_READ, snapshotGate.inventoryIsolation());
        assertTrue(snapshotGate.accountingReadOnly());
        assertEquals(Connection.TRANSACTION_REPEATABLE_READ, snapshotGate.accountingIsolation());
        assertNotNull(snapshotGate.inventoryTransactionName());
        assertEquals(snapshotGate.inventoryTransactionName(), snapshotGate.accountingTransactionName());
    }
}