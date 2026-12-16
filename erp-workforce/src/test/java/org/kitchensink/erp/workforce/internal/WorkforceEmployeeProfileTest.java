// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** Verifies identical employee profile submissions remain audit no-ops after Workforce history exists. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_profile_noop_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
class WorkforceEmployeeProfileTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired
    private WorkforceService workforce;
    @Autowired
    private PlatformService platform;

    @Test
    void unchangedProfileSubmissionAfterTimeAndLeaveHistoryIsAnAuditNoOp() {
        long entityId = newEntity();
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional profile team");
        long employeeId = workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional profile employee", new BigDecimal("20.0000"), 20);
        var original = workforce.employees(ADMIN, entityId).getFirst();

        workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"),
                LocalDate.of(2028, 11, 6), BigDecimal.ONE, null, null, key("time"));
        workforce.requestLeave(ADMIN, entityId, employeeId, reference("LEAVE"),
                LocalDate.of(2028, 12, 21), LocalDate.of(2028, 12, 21), "Fictional leave history", key("leave"));
        var timeBefore = workforce.timeEntries(ADMIN, entityId);
        var leaveBefore = workforce.leaveRequests(ADMIN, entityId);
        assertEquals(1, timeBefore.size());
        assertEquals(1, leaveBefore.size());

        var changed = workforce.updateEmployeeProfile(ADMIN, entityId, employeeId, teamId,
                "Fictional profile employee updated", original.hourlyRate(), original.annualLeaveDays(),
                "Fictional display label correction");
        assertNotEquals(original.displayName(), changed.displayName());
        String auditSearch = "Workforce EMPLOYEE_UPDATED EMPLOYEE " + employeeId;
        var auditBeforeNoOp = platform.searchAudit(ADMIN, auditSearch, 0, 100);
        assertEquals(1, auditBeforeNoOp.entries().size());

        var unchanged = workforce.updateEmployeeProfile(ADMIN, entityId, employeeId, teamId,
                changed.displayName(), changed.hourlyRate(), changed.annualLeaveDays(), "Fictional no-op request");

        assertEquals(changed, unchanged);
        assertEquals(teamId, unchanged.teamId());
        assertEquals("Fictional profile employee updated", unchanged.displayName());
        assertEquals(new BigDecimal("20.0000"), unchanged.hourlyRate());
        assertEquals(20, unchanged.annualLeaveDays());
        assertEquals(auditBeforeNoOp, platform.searchAudit(ADMIN, auditSearch, 0, 100));
        assertEquals(timeBefore, workforce.timeEntries(ADMIN, entityId));
        assertEquals(leaveBefore, workforce.leaveRequests(ADMIN, entityId));
    }

    private long newEntity() {
        String code = reference("WFP");
        platform.createLegalEntity(ADMIN, code, "Fictional profile no-op entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String key(String prefix) {
        return prefix + ":" + UUID.randomUUID();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}