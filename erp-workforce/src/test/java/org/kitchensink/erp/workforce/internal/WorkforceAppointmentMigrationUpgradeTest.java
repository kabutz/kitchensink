// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointment;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentRequest;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Upgrades a disposable file-H2 database from the V18007 schema and reloads persisted appointments. */
class WorkforceAppointmentMigrationUpgradeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDateTime NINE = LocalDateTime.of(2029, 2, 5, 9, 0);

    @TempDir
    private Path temporaryDirectory;

    @Test
    void upgradeFromV18007PreservesDataAndAppointmentsSurviveReopen() {
        Path database = temporaryDirectory.resolve("workforce-appointment-upgrade");
        long entityId;
        long employeeId;
        try (ConfigurableApplicationContext context = open(database, "18007")) {
            PlatformService platform = context.getBean(PlatformService.class);
            WorkforceService workforce = context.getBean(WorkforceService.class);
            String code = "UP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            platform.createLegalEntity(ADMIN, code, "Fictional upgrade entity", "EUR");
            entityId = platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
            long teamId = workforce.createTeam(ADMIN, entityId, "TEAM-UP", "Fictional upgrade team");
            employeeId = workforce.createEmployee(ADMIN, entityId, teamId, "EMP-UP", "Fictional upgrade employee",
                    new BigDecimal("20.0000"), 20);
            workforce.scheduleShift(ADMIN, entityId, employeeId, NINE, NINE.plusHours(8));
            assertEquals("18007", context.getBean(Flyway.class).info().current().getVersion().getVersion());
        }
        long appointmentId;
        WorkforceServiceAppointment booked;
        try (ConfigurableApplicationContext context = open(database, null)) {
            assertEquals(0, context.getBean(Flyway.class).info().pending().length);
            assertEquals("18008", context.getBean(Flyway.class).info().current().getVersion().getVersion());
            WorkforceService workforce = context.getBean(WorkforceService.class);
            assertEquals(1, workforce.employees(ADMIN, entityId).size());
            booked = workforce.createServiceAppointment(ADMIN, entityId, new WorkforceServiceAppointmentRequest(
                    "upgrade-key", 42, employeeId, "rev-1", List.of(), NINE.plusHours(1), null,
                    NINE.plusHours(2), null));
            appointmentId = booked.id();
        }
        try (ConfigurableApplicationContext context = open(database, null)) {
            WorkforceService workforce = context.getBean(WorkforceService.class);
            WorkforceServiceAppointment reloaded = workforce.serviceAppointment(ADMIN, entityId, appointmentId);
            assertEquals(booked, reloaded);
            assertEquals(WorkforceServiceAppointmentStatus.BOOKED, reloaded.status());
            assertEquals(booked, workforce.createServiceAppointment(ADMIN, entityId,
                    new WorkforceServiceAppointmentRequest("upgrade-key", 42, employeeId, "rev-1", List.of(),
                            NINE.plusHours(1), null, NINE.plusHours(2), null)));
            WorkforceServiceAppointment cancelled =
                    workforce.cancelServiceAppointment(ADMIN, entityId, appointmentId, "upgrade-cancel", "Reload check");
            assertTrue(cancelled.cancelledAt() != null);
        }
        try (ConfigurableApplicationContext context = open(database, null)) {
            assertEquals(WorkforceServiceAppointmentStatus.CANCELLED, context.getBean(WorkforceService.class)
                    .serviceAppointment(ADMIN, entityId, appointmentId).status());
        }
    }

    private ConfigurableApplicationContext open(Path database, String target) {
        List<String> arguments = new java.util.ArrayList<>(List.of(
                "--spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath(),
                "--spring.datasource.username=sa",
                "--spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                        + "classpath:META-INF/kitchensink/workforce/db/migration",
                "--spring.aop.proxy-target-class=false", "--spring.main.banner-mode=off"));
        if (target != null) {
            arguments.add("--spring.flyway.target=" + target);
        }
        return new SpringApplicationBuilder(WorkforceTestApplication.class)
                .web(WebApplicationType.NONE).run(arguments.toArray(String[]::new));
    }
}
