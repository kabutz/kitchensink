// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.ServiceChargeAuthorization;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationRequest;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationService;
import org.kitchensink.erp.service.api.ServiceSkillMappingEntry;
import org.kitchensink.erp.service.api.ServiceSkillMappingService;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketSkillRequirement;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionConflictException;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.workflow.api.ServiceAppointmentBookingRequest;
import org.kitchensink.erp.workflow.api.ServiceAppointmentRelationship;
import org.kitchensink.erp.workflow.api.ServiceAppointmentState;
import org.kitchensink.erp.workflow.api.ServiceAppointmentWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointment;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentSkillRequirement;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentStatus;
import org.kitchensink.erp.workforce.api.WorkforceSkillLevel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Workflow-coordinated Service ticket appointments against real Service, Workforce and Platform owners. */
@SpringBootTest(classes = ServiceAppointmentTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ServiceAppointmentWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate DAY = LocalDate.of(2030, 7, 1);
    /** Past for any run; the Workforce clock is the real clock because skill dates may not be in the future. */
    private static final LocalDate ASSESSED_ON = LocalDate.of(2026, 1, 1);
    private static final LocalDateTime NINE = DAY.atTime(9, 0);
    private static final LocalDateTime ELEVEN = DAY.atTime(11, 0);
    private static final String MAPPED = "WF-APPT-MAPPED";
    private static final String NO_SKILL = "WF-APPT-NOSKILL";
    private static final String UNMAPPED = "WF-APPT-UNMAPPED";
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger RUN = new AtomicInteger();
    private static final AtomicInteger REFERENCE = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private ServiceTicketService tickets;
    @Autowired private ServiceSkillMappingService skillMappings;
    @Autowired private ServiceChargeAuthorizationService authorizations;
    @Autowired private ServiceBillableWorkService billableWork;
    @Autowired private WorkforceService workforce;
    @Autowired private ServiceAppointmentWorkflowService workflow;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long customerId;
    private long billingAddressId;
    private long equipmentSkuId;
    private long teamId;
    private long employeeId;

    /** Registers an isolated file-H2 database and every owner-module migration location. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", ServiceAppointmentWorkflowTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates a customer, equipment SKU, skill mapping and a qualified employee with a covering shift. */
    @BeforeEach
    void setUpFixture() {
        ServiceAppointmentTestApplication.clearFault();
        suffix = Integer.toString(RUN.incrementAndGet());
        String customerReference = reference("APCUST");
        customerId = crm.createAccount(ADMIN, ENTITY_ID, customerReference, "Appointment customer " + suffix,
                AccountType.ORGANIZATION, null, customerReference + "-ID", null);
        crm.setCreditStatus(ADMIN, ENTITY_ID, customerId, org.kitchensink.erp.crm.api.CreditStatus.APPROVED);
        billingAddressId = crm.createAddress(ADMIN, ENTITY_ID, customerId, AddressType.BILLING,
                "1 Appointment Lane", "Unit 3", "Utrecht", "Utrecht", "3511AA", "NL");
        String family = reference("APFAM");
        String category = reference("APCAT");
        catalog.createFamily(ADMIN, ENTITY_ID, family, "Appointment family " + suffix);
        catalog.createCategory(ADMIN, ENTITY_ID, category, "Appointment category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        equipmentSkuId = catalog.createProduct(ADMIN, ENTITY_ID, reference("AP-EQUIP"),
                "Appointment equipment " + suffix, family, category, "EA", TrackingPolicy.SERIAL,
                null, null, null, null, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, equipmentSkuId, CatalogLifecycle.ACTIVE);
        skillMappings.publishRevision(ADMIN, ENTITY_ID, "appointment-map-" + suffix, List.of(
                new ServiceSkillMappingEntry(MAPPED, List.of(
                        new ServiceTicketSkillRequirement("ELEC_HV", "INTERMEDIATE"),
                        new ServiceTicketSkillRequirement("WELD-TIG", "BASIC"))),
                new ServiceSkillMappingEntry(NO_SKILL, List.of())));

        teamId = workforce.createTeam(ADMIN, ENTITY_ID, reference("APTEAM"), "Appointment team " + suffix);
        employeeId = qualifiedEmployee();
    }

    /** Disarms any fault left by a failed test. */
    @AfterEach
    void clearFault() {
        ServiceAppointmentTestApplication.clearFault();
    }

    /** A resolved OPEN ticket books once with the ticket's own skills; exact replays skip revalidation. */
    @Test
    void booksResolvedTicketOnceAndReplaysWithoutRevalidation() {
        long ticketId = openTicket(MAPPED);
        int auditsBefore = auditCount();

        ServiceAppointmentRelationship booked = workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                booking(employeeId, "  Appt-A:1 "));

        assertEquals(ServiceAppointmentState.ACTIVE, booked.state());
        assertEquals(ticketId, booked.ticketId());
        assertEquals(employeeId, booked.employeeId());
        assertEquals("appt-a:1", booked.createKey());
        assertEquals(NINE, booked.startsAt());
        assertEquals(ELEVEN, booked.endsAt());
        assertEquals(1, booked.history().size());
        assertEquals(ServiceAppointmentWorkflowServiceImpl.CREATE, booked.history().getFirst().operation());
        WorkforceServiceAppointment appointment = workforce.serviceAppointment(ADMIN, ENTITY_ID,
                booked.appointmentId());
        assertEquals(WorkforceServiceAppointmentStatus.BOOKED, appointment.status());
        assertEquals("appt-a:1", appointment.createKey());
        assertEquals(ticketId, appointment.serviceTicketId());
        assertEquals(tickets.ticket(ADMIN, ENTITY_ID, ticketId).skillSnapshot().mappingRevision(),
                appointment.skillMappingRevision());
        assertEquals(List.of(
                        new WorkforceServiceAppointmentSkillRequirement("ELEC_HV", WorkforceSkillLevel.INTERMEDIATE),
                        new WorkforceServiceAppointmentSkillRequirement("WELD-TIG", WorkforceSkillLevel.BASIC)),
                appointment.requiredSkills());
        assertTrue(platform.audit(ADMIN).stream().anyMatch(entry -> entry.toString().contains(
                "Workflow booked Workforce appointment " + booked.appointmentId())));
        assertTrue(auditCount() > auditsBefore);

        // A later mapping revision does not change the replay; no second Workforce call or audit happens.
        skillMappings.publishRevision(ADMIN, ENTITY_ID, "appointment-remap-" + suffix,
                List.of(new ServiceSkillMappingEntry(NO_SKILL, List.of())));
        int auditsAfterBooking = auditCount();
        assertEquals(booked, workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                booking(employeeId, "APPT-A:1")));
        assertEquals(auditsAfterBooking, auditCount());
        assertThrows(IllegalArgumentException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, new ServiceAppointmentBookingRequest(employeeId, "appt-a:1", NINE, null,
                        DAY.atTime(10, 0), null)));
        assertEquals(booked, workflow.serviceAppointment(VIEWER, ENTITY_ID, ticketId));
        assertEquals(1, rows("workflow_service_appointment"));
    }

    /** An explicit no-skill mapping books; a missing mapping, ineligible states and bad input fail closed. */
    @Test
    void ineligibleTicketsAndInputsRejectWithoutWrites() {
        long unresolved = openTicket(UNMAPPED);
        long waiting = openTicket(MAPPED);
        tickets.transition(ADMIN, ENTITY_ID, waiting, transition("wait-start", ServiceTicketCommand.START_WORK));
        tickets.transition(ADMIN, ENTITY_ID, waiting, transition("wait", ServiceTicketCommand.WAIT_FOR_PARTS));
        long cancelled = openTicket(MAPPED);
        tickets.transition(ADMIN, ENTITY_ID, cancelled, transition("cancel", ServiceTicketCommand.CANCEL));
        long noShiftEmployee = workforce.createEmployee(ADMIN, ENTITY_ID, teamId, reference("APNOSHIFT"),
                "Unscheduled Example " + suffix, new BigDecimal("20.0000"), 20);
        long ticketId = openTicket(MAPPED);
        int auditsBefore = auditCount();
        int relationshipsBefore = rows("workflow_service_appointment");
        int appointmentsBefore = rows("workforce_service_appointment");

        assertThrows(IllegalStateException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                unresolved, booking(employeeId, "x-unresolved-" + suffix)));
        assertThrows(IllegalStateException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                waiting, booking(employeeId, "x-waiting-" + suffix)));
        assertThrows(IllegalStateException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                cancelled, booking(employeeId, "x-cancelled-" + suffix)));
        assertThrows(IllegalArgumentException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                9_999_999L, booking(employeeId, "x-missing-" + suffix)));
        assertThrows(IllegalStateException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, booking(noShiftEmployee, "x-noshift-" + suffix)));
        assertThrows(SecurityException.class, () -> workflow.bookServiceAppointment(VIEWER, ENTITY_ID,
                ticketId, booking(employeeId, "x-viewer-" + suffix)));
        for (String key : java.util.Arrays.asList(null, "", "   ", "-lead", "has space", "bad/slash",
                "k".repeat(101))) {
            assertThrows(IllegalArgumentException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                    ticketId, booking(employeeId, key)), String.valueOf(key));
        }
        assertEquals("k".repeat(100), ServiceAppointmentWorkflowServiceImpl.canonicalKey(" " + "K".repeat(100)));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.serviceAppointment(ADMIN, ENTITY_ID, ticketId));

        assertEquals(relationshipsBefore, rows("workflow_service_appointment"));
        assertEquals(appointmentsBefore, rows("workforce_service_appointment"));
        assertEquals(auditsBefore, auditCount());

        long noSkill = openTicket(NO_SKILL);
        ServiceAppointmentRelationship booked = workflow.bookServiceAppointment(ADMIN, ENTITY_ID, noSkill,
                booking(noShiftEmployeeWithShift(noShiftEmployee), "x-noskill-" + suffix));
        assertTrue(workforce.serviceAppointment(ADMIN, ENTITY_ID, booked.appointmentId()).requiredSkills().isEmpty());
    }

    /** Bookable-target commands pass; commands leaving OPEN/IN_PROGRESS conflict until the appointment ends. */
    @Test
    void activeAppointmentGuardsEveryPublicTicketStateChange() {
        long ticketId = openTicket(MAPPED);
        workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId, booking(employeeId, "guard-" + suffix));

        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.transition(ADMIN, ENTITY_ID, ticketId,
                transition("start", ServiceTicketCommand.START_WORK)).state());
        int historyBefore = tickets.ticket(ADMIN, ENTITY_ID, ticketId).history().size();
        int auditsBefore = auditCount();
        for (ServiceTicketCommand command : List.of(ServiceTicketCommand.WAIT_FOR_PARTS,
                ServiceTicketCommand.COMPLETE_NO_PARTS, ServiceTicketCommand.CANCEL)) {
            assertThrows(ServiceTicketTransitionConflictException.class, () -> tickets.transition(ADMIN,
                    ENTITY_ID, ticketId, transition("blocked-" + command, command)), command.name());
            assertThrows(ServiceTicketTransitionConflictException.class, () -> workflow.transitionTicket(ADMIN,
                    ENTITY_ID, ticketId, transition("wrapped-" + command, command)), command.name());
        }
        // The guard runs before Service looks for parts evidence, so the conflict wins over the missing source.
        assertThrows(ServiceTicketTransitionConflictException.class,
                () -> tickets.completeWithParts(ADMIN, ENTITY_ID, ticketId, 9_999_999L));
        ServiceTicket unchanged = tickets.ticket(ADMIN, ENTITY_ID, ticketId);
        assertEquals(ServiceTicketState.IN_PROGRESS, unchanged.state());
        assertEquals(historyBefore, unchanged.history().size());
        assertEquals(auditsBefore, auditCount());

        workflow.cancelServiceAppointment(ADMIN, ENTITY_ID, ticketId, "guard-cancel-" + suffix, "Customer moved");
        assertEquals(ServiceTicketState.WAITING_FOR_PARTS, workflow.transitionTicket(ADMIN, ENTITY_ID, ticketId,
                transition("after-cancel", ServiceTicketCommand.WAIT_FOR_PARTS)).state());
    }

    /** Billable completion with an active appointment fails before any evidence is written; it retries once. */
    @Test
    void billableCompletionIsBlockedBeforeEvidenceAndSucceedsAfterCancellation() {
        long ticketId = openTicket(MAPPED);
        ServiceBillableWorkRequest request = coveredWork(ticketId);
        workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId, booking(employeeId, "billable-" + suffix));
        int workBefore = rows("service_billable_work");
        int auditsBefore = auditCount();

        assertThrows(ServiceTicketTransitionConflictException.class,
                () -> billableWork.recordCompletion(ADMIN, ENTITY_ID, ticketId, request));
        assertEquals(workBefore, rows("service_billable_work"));
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, ENTITY_ID, ticketId).state());
        assertEquals(auditsBefore, auditCount());

        workflow.cancelServiceAppointment(ADMIN, ENTITY_ID, ticketId, "billable-cancel-" + suffix, "Work done");
        billableWork.recordCompletion(ADMIN, ENTITY_ID, ticketId, request);
        assertEquals(workBefore + 1, rows("service_billable_work"));
        assertEquals(ServiceTicketState.COMPLETED_NO_PARTS, tickets.ticket(ADMIN, ENTITY_ID, ticketId).state());
    }

    /** Cancellation keeps history, releases availability, replays exactly and requires a fresh key to rebook. */
    @Test
    void cancellationRetainsHistoryReplaysAndAllowsRebooking() {
        long ticketId = openTicket(MAPPED);
        ServiceAppointmentRelationship booked = workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                booking(employeeId, "cx-book-" + suffix));
        assertThrows(IllegalStateException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, booking(employeeId, "cx-second-" + suffix)));
        assertThrows(IllegalArgumentException.class, () -> workflow.cancelServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, "cx-cancel-" + suffix, "   "));
        assertThrows(IllegalArgumentException.class, () -> workflow.cancelServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, "cx-cancel-" + suffix, "r".repeat(301)));

        ServiceAppointmentRelationship cancelled = workflow.cancelServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                " CX-Cancel-" + suffix, "  Customer rescheduled ");

        assertEquals(ServiceAppointmentState.CANCELLED, cancelled.state());
        assertEquals(booked.id(), cancelled.id());
        assertEquals("cx-cancel-" + suffix, cancelled.cancelKey());
        assertEquals("Customer rescheduled", cancelled.cancelReason());
        assertEquals(2, cancelled.history().size());
        assertEquals(booked.history().getFirst(), cancelled.history().getFirst());
        assertEquals(ServiceAppointmentState.CANCELLED, cancelled.history().get(1).state());
        assertEquals(WorkforceServiceAppointmentStatus.CANCELLED,
                workforce.serviceAppointment(ADMIN, ENTITY_ID, booked.appointmentId()).status());
        assertEquals(cancelled, workflow.cancelServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                "cx-cancel-" + suffix, "Customer rescheduled"));
        assertThrows(IllegalArgumentException.class, () -> workflow.cancelServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, "cx-cancel-" + suffix, "Different reason"));
        assertThrows(IllegalStateException.class, () -> workflow.cancelServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, "cx-other-" + suffix, "Customer rescheduled"));
        assertEquals(cancelled, workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                booking(employeeId, "cx-book-" + suffix)));

        ServiceAppointmentRelationship rebooked = workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                booking(employeeId, "cx-rebook-" + suffix));
        assertEquals(ServiceAppointmentState.ACTIVE, rebooked.state());
        assertTrue(rebooked.id() != booked.id());
        assertNull(rebooked.cancelKey());
        assertEquals(rebooked, workflow.serviceAppointment(ADMIN, ENTITY_ID, ticketId));
    }

    /** A failure after Workforce, after Workflow writes, or after audit rolls everything back; retry succeeds. */
    @Test
    void participantFailuresRollBackThenRetrySucceeds() {
        long ticketId = openTicket(MAPPED);
        String key = "fail-" + suffix;
        int appointmentsBefore = rows("workforce_service_appointment");
        int auditsBefore = auditCount();
        for (String method : List.of("createServiceAppointment", "recordAuditEvent")) {
            ServiceAppointmentTestApplication.failAfter(method);
            assertThrows(IllegalStateException.class, () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID,
                    ticketId, booking(employeeId, key)), method);
            assertEquals(appointmentsBefore, rows("workforce_service_appointment"), method);
            assertEquals(0, ticketRelationships(ticketId), method);
            assertEquals(auditsBefore, auditCount(), method);
        }
        ServiceAppointmentRelationship booked = workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                booking(employeeId, key));

        ServiceAppointmentTestApplication.failAfter("cancelServiceAppointment");
        assertThrows(IllegalStateException.class, () -> workflow.cancelServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, "fail-cancel-" + suffix, "Injected"));
        assertEquals(booked, workflow.serviceAppointment(ADMIN, ENTITY_ID, ticketId));
        assertEquals(WorkforceServiceAppointmentStatus.BOOKED,
                workforce.serviceAppointment(ADMIN, ENTITY_ID, booked.appointmentId()).status());
        assertEquals(ServiceAppointmentState.CANCELLED, workflow.cancelServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, "fail-cancel-" + suffix, "Injected").state());
    }

    /** Same ticket with two employees, and booking against a blocking transition, each have one winner. */
    @Test
    void concurrentBookingsAndTransitionsHaveOneWinner() throws Exception {
        long ticketId = openTicket(MAPPED);
        long otherEmployee = qualifiedEmployee();
        List<Object> sameTicket = race(List.of(
                () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId, booking(employeeId, "r1-" + suffix)),
                () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                        booking(otherEmployee, "r2-" + suffix))));
        assertEquals(1, sameTicket.stream().filter(ServiceAppointmentRelationship.class::isInstance).count());
        assertEquals(1, sameTicket.stream().filter(IllegalStateException.class::isInstance).count());
        assertEquals(1, ticketRelationships(ticketId));

        long raced = openTicket(MAPPED);
        List<Object> bookingVsCancel = race(List.of(
                () -> workflow.bookServiceAppointment(ADMIN, ENTITY_ID, raced,
                        booking(otherEmployee, "r3-" + suffix)),
                () -> tickets.transition(ADMIN, ENTITY_ID, raced, transition("race-cancel",
                        ServiceTicketCommand.CANCEL))));
        boolean booked = bookingVsCancel.get(0) instanceof ServiceAppointmentRelationship;
        boolean ticketCancelled = bookingVsCancel.get(1) instanceof ServiceTicket;
        assertTrue(booked ^ ticketCancelled, bookingVsCancel.toString());
        assertEquals(booked ? ServiceTicketState.OPEN : ServiceTicketState.CANCELLED,
                tickets.ticket(ADMIN, ENTITY_ID, raced).state());
        assertEquals(booked ? 1 : 0, ticketRelationships(raced));
    }

    /** The relationship, its history and the Workforce appointment survive reopening the file database. */
    @Test
    void relationshipSurvivesApplicationRestart() {
        long ticketId = openTicket(MAPPED);
        workflow.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId, booking(employeeId, "reload-" + suffix));
        ServiceAppointmentRelationship cancelled = workflow.cancelServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                "reload-cancel-" + suffix, "Reload check");

        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                ServiceAppointmentTestApplication.class).web(WebApplicationType.NONE)
                .properties(contextProperties(databaseUrl())).run()) {
            ServiceAppointmentWorkflowService reloadedWorkflow =
                    reloaded.getBean(ServiceAppointmentWorkflowService.class);
            assertEquals(cancelled, reloadedWorkflow.serviceAppointment(ADMIN, ENTITY_ID, ticketId));
            assertEquals(WorkforceServiceAppointmentStatus.CANCELLED, reloaded.getBean(WorkforceService.class)
                    .serviceAppointment(ADMIN, ENTITY_ID, cancelled.appointmentId()).status());
        }
    }

    /** The coordinator refuses to exist without the transition guard it relies on. */
    @Test
    void coordinatorRequiresTheTransitionGuard() {
        assertThrows(NullPointerException.class, () -> new ServiceAppointmentWorkflowServiceImpl(jdbc, platform,
                tickets, workforce, null, java.time.Clock.systemUTC()));
    }

    private long qualifiedEmployee() {
        long id = workforce.createEmployee(ADMIN, ENTITY_ID, teamId, reference("APEMP"),
                "Qualified Example " + suffix, new BigDecimal("20.0000"), 20);
        workforce.recordSkillAssessment(ADMIN, ENTITY_ID, id, "ELEC_HV", "Fictional HV practice",
                WorkforceSkillLevel.ADVANCED, ASSESSED_ON, null, "assess-hv-" + id);
        workforce.recordSkillAssessment(ADMIN, ENTITY_ID, id, "WELD-TIG", "Fictional TIG practice",
                WorkforceSkillLevel.BASIC, ASSESSED_ON, null, "assess-tig-" + id);
        workforce.scheduleShift(ADMIN, ENTITY_ID, id, DAY.atTime(8, 0), DAY.atTime(17, 0));
        return id;
    }

    private long noShiftEmployeeWithShift(long id) {
        workforce.scheduleShift(ADMIN, ENTITY_ID, id, DAY.atTime(8, 0), DAY.atTime(17, 0));
        return id;
    }

    private ServiceAppointmentBookingRequest booking(long employee, String key) {
        return new ServiceAppointmentBookingRequest(employee, key, NINE, null, ELEVEN, null);
    }

    private ServiceTicketTransitionRequest transition(String key, ServiceTicketCommand command) {
        return new ServiceTicketTransitionRequest(reference(key.replace('_', '-')), command, "Appointment test " + key);
    }

    private long openTicket(String issueCode) {
        long assetId = 80_000L + REFERENCE.incrementAndGet();
        var account = crm.account(ADMIN, ENTITY_ID, customerId);
        var sku = catalog.sku(ADMIN, ENTITY_ID, equipmentSkuId);
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive, "
                        + "warranty_evidence_reference, registered_by, registered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, assetId, reference("AP-ASSET"), customerId, account.reference(), account.name(),
                equipmentSkuId, sku.sku(), sku.name(), reference("AP-SERIAL"), 110_000L + assetId,
                reference("AP-SO"), 210_000L + assetId, reference("AP-SHIP"), Date.valueOf(LocalDate.of(2029, 1, 1)),
                Date.valueOf(LocalDate.of(2031, 1, 1)), reference("AP-WARRANTY"), ADMIN.id(),
                "2030-06-15T10:00:00Z");
        jdbc.update("INSERT INTO service_installed_asset_event (entity_id, asset_id, event_number, event_type, "
                        + "detail, actor_id, occurred_at) VALUES (?, ?, 1, 'REGISTERED', ?, ?, ?)",
                ENTITY_ID, assetId, "Appointment installed-asset fixture", ADMIN.id(), "2030-06-15T10:00:00Z");
        return tickets.openTicket(ADMIN, ENTITY_ID, new ServiceTicketOpenRequest(reference("AP-TICKET"),
                assetId, issueCode, "Appointment ticket", new ServiceSlaPolicy(java.time.Duration.ofHours(8)),
                new BusinessHoursCalendar(ZoneId.of("UTC"), Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                        DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                        LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of()),
                reference("AP-SLA"))).id();
    }

    /** Authorizes covered labor and starts work, returning a no-parts completion request. */
    private ServiceBillableWorkRequest coveredWork(long ticketId) {
        List<ServiceChargeAuthorizationRequest.Line> lines = new ArrayList<>();
        lines.add(new ServiceChargeAuthorizationRequest.Line(1, ServiceChargeAuthorizationRequest.LineType.LABOR,
                "Covered appointment labor", null, "HOUR", BigDecimal.ZERO, null, null, null, null, null, null,
                ServiceChargeAuthorizationRequest.Disposition.COVERED, reference("AP-COVER")));
        ServiceChargeAuthorization authorization = authorizations.authorize(ADMIN, ENTITY_ID, ticketId,
                new ServiceChargeAuthorizationRequest(stableKey("AP-AUTH"), "COVERAGE_DECISION",
                        reference("AP-AUTH"), "REV-1", LocalDate.of(2030, 6, 15), reference("AP-APPROVAL"),
                        billingAddressId, 1, "EUR", lines));
        tickets.transition(ADMIN, ENTITY_ID, ticketId, transition("bill-start", ServiceTicketCommand.START_WORK));
        return new ServiceBillableWorkRequest(stableKey("AP-COMPLETE"), authorization.id(),
                reference("AP-EVIDENCE"), LocalDate.of(2030, 6, 15),
                List.of(new ServiceBillableWorkRequest.Line(1, 1, BigDecimal.ONE, null, null)));
    }

    private List<Object> race(List<Callable<Object>> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> task : tasks) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Race start timed out");
                    }
                    try {
                        return task.call();
                    } catch (RuntimeException exception) {
                        return exception;
                    }
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private int rows(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?", Integer.class,
                ENTITY_ID);
    }

    private int ticketRelationships(long ticketId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workflow_service_appointment WHERE entity_id = ? "
                + "AND ticket_id = ?", Integer.class, ENTITY_ID, ticketId);
    }

    private int auditCount() {
        return platform.audit(ADMIN).size();
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("service-appointment-workflow").toAbsolutePath()
                .normalize() + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }

    private static String[] contextProperties(String url) {
        return new String[]{"spring.datasource.url=" + url, "spring.datasource.username=sa",
                "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off"};
    }

    private String reference(String prefix) {
        return prefix.toUpperCase(java.util.Locale.ROOT) + "-" + suffix + "-" + REFERENCE.incrementAndGet();
    }

    private String stableKey(String value) {
        return UUID.nameUUIDFromBytes((suffix + "-" + value).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString();
    }
}
