// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Verifies public ticket DTO boundaries and every published state/command combination. */
class ServiceTicketContractTest {
    private static final LocalDate OPENED_ON = LocalDate.of(2026, 3, 15);
    private static final LocalDate COVERAGE_START = LocalDate.of(2026, 1, 1);
    private static final LocalDate COVERAGE_END = LocalDate.of(2026, 12, 31);
    private static final Instant OPENED_AT = Instant.parse("2026-03-15T10:15:30Z");

    /** SRV-TICKET-CONTRACT-01: validates evidence, bounded texts, page metadata and immutable ticket lineage. */
    @Test
    void rejectsMalformedTicketRequestsAndSnapshots() {
        assertThrows(NullPointerException.class, () -> new ServiceTicketStateCount(null, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTicketStateCount(ServiceTicketState.OPEN, -1));

        ServiceTicketOpenRequest validRequest = openRequest("ticket-key", 10, calendar(Set.of()));
        assertThrows(IllegalArgumentException.class, () -> openRequest("bad key", 10, calendar(Set.of())));
        assertThrows(IllegalArgumentException.class, () -> openRequest("bad-asset", 0, calendar(Set.of())));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketOpenRequest("bad-issue", 10,
                "issue code", "Description", policy(), calendar(Set.of()), "agreement"));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketOpenRequest("empty-description", 10,
                "LEAK", " ", policy(), calendar(Set.of()), "agreement"));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketOpenRequest("long-description", 10,
                "LEAK", "D".repeat(2001), policy(), calendar(Set.of()), "agreement"));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketOpenRequest("empty-sla-evidence", 10,
                "LEAK", "Description", policy(), calendar(Set.of()), " "));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketOpenRequest("long-sla-evidence", 10,
                "LEAK", "Description", policy(), calendar(Set.of()), "E".repeat(161)));
        Set<LocalDate> excessHolidays = IntStream.range(0, 367)
                .mapToObj(index -> LocalDate.of(2026, 1, 1).plusDays(index)).collect(Collectors.toSet());
        assertThrows(IllegalArgumentException.class, () -> openRequest("too-many-holidays", 10, calendar(excessHolidays)));
        assertEquals("LEAK", validRequest.issueCode());

        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTicketTransitionRequest("bad key", ServiceTicketCommand.START_WORK, "detail"));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTicketTransitionRequest("transition-empty", ServiceTicketCommand.START_WORK, " "));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketTransitionRequest("transition-long",
                ServiceTicketCommand.START_WORK, "D".repeat(501)));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTicketWorkNoteRequest("bad key", "note"));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTicketWorkNoteRequest("note-empty", " "));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTicketWorkNoteRequest("note-long", "N".repeat(2001)));

        assertThrows(IllegalArgumentException.class,
                () -> history(0, "key", "OPENED", null, ServiceTicketState.OPEN, "detail", "admin"));
        assertThrows(IllegalArgumentException.class,
                () -> history(1, " ", "OPENED", null, ServiceTicketState.OPEN, "detail", "admin"));
        assertThrows(IllegalArgumentException.class,
                () -> history(1, "key", " ", null, ServiceTicketState.OPEN, "detail", "admin"));
        assertThrows(IllegalArgumentException.class,
                () -> history(1, "key", "OPENED", null, ServiceTicketState.OPEN, " ", "admin"));
        assertThrows(IllegalArgumentException.class,
                () -> history(1, "key", "OPENED", null, ServiceTicketState.OPEN, "detail", " "));

        ServiceTicket validTicket = new TicketValues().build();
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketPage(List.of(validTicket), -1, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketPage(List.of(validTicket), 1001, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketPage(List.of(validTicket), 0, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketPage(List.of(validTicket), 0, 101, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTicketPage(List.of(validTicket, validTicket), 0, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketSlaStatus(0, OPENED_AT,
                new ServiceSlaEvaluation(Duration.ZERO, Duration.ofHours(1), Duration.ofHours(1), false)));

        assertInvalidTicket(values -> values.id = 0);
        assertInvalidTicket(values -> values.entityId = 0);
        assertInvalidTicket(values -> values.assetId = 0);
        assertInvalidTicket(values -> values.customerAccountId = 0);
        assertInvalidTicket(values -> values.skuId = 0);
        assertInvalidTicket(values -> values.sourceSalesOrderId = 0);
        assertInvalidTicket(values -> values.sourceShipmentId = 0);
        assertInvalidTicket(values -> values.reference = " ");
        assertInvalidTicket(values -> values.customerReference = " ");
        assertInvalidTicket(values -> values.customerName = " ");
        assertInvalidTicket(values -> values.skuCode = " ");
        assertInvalidTicket(values -> values.skuName = " ");
        assertInvalidTicket(values -> values.serialCode = " ");
        assertInvalidTicket(values -> values.sourceSalesOrderReference = " ");
        assertInvalidTicket(values -> values.sourceShipmentReference = " ");
        assertInvalidTicket(values -> values.issueCode = " ");
        assertInvalidTicket(values -> values.description = " ");
        assertInvalidTicket(values -> values.warrantyEvidenceReference = " ");
        assertInvalidTicket(values -> values.slaEvidenceReference = " ");
        assertInvalidTicket(values -> values.history = List.of());
        TicketValues missingSkillSnapshot = new TicketValues();
        missingSkillSnapshot.skillSnapshot = null;
        assertThrows(NullPointerException.class, missingSkillSnapshot::build);
        assertInvalidTicket(values -> values.warrantyCoverage = coverage(99, 60, "SERIAL-1", "LEAK", OPENED_ON));
        assertInvalidTicket(values -> values.warrantyCoverage = coverage(50, 99, "SERIAL-1", "LEAK", OPENED_ON));
        assertInvalidTicket(values -> values.warrantyCoverage = coverage(50, 60, "OTHER", "LEAK", OPENED_ON));
        assertInvalidTicket(values -> values.warrantyCoverage = coverage(50, 60, "SERIAL-1", "OTHER", OPENED_ON));
        assertInvalidTicket(values -> values.warrantyCoverage = coverage(50, 60, "SERIAL-1", "LEAK", OPENED_ON.plusDays(1)));
        assertTrue(new TicketValues().build().history().getFirst().eventType().equals("OPENED"));
    }

    /** SRV-TICKET-SLA-POPULATION-CONTRACT-01: constrains aggregate counts and opening interval metadata. */
    @Test
    void validatesSlaBacklogSnapshotCountsAndOpeningInterval() {
        ServiceSlaBacklogSnapshot snapshot = new ServiceSlaBacklogSnapshot(1, OPENED_AT,
                OPENED_AT.plusSeconds(1), OPENED_AT, OPENED_AT, 2, 1);
        assertEquals(2, snapshot.eligibleTicketCount());
        assertEquals(1, snapshot.breachedTicketCount());
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaBacklogSnapshot(0, OPENED_AT,
                OPENED_AT.plusSeconds(1), OPENED_AT, OPENED_AT, 2, 1));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaBacklogSnapshot(1,
                OPENED_AT.plusSeconds(1), OPENED_AT, OPENED_AT, OPENED_AT, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaBacklogSnapshot(1, OPENED_AT,
                OPENED_AT.plusSeconds(1), OPENED_AT, OPENED_AT, 1, 2));
    }

    private static ServiceTicketOpenRequest openRequest(String key, long assetId, BusinessHoursCalendar calendar) {
        return new ServiceTicketOpenRequest(key, assetId, "leak", "Reported issue", policy(), calendar, "SLA-DOC");
    }

    private static ServiceSlaPolicy policy() {
        return new ServiceSlaPolicy(Duration.ofHours(1));
    }

    private static BusinessHoursCalendar calendar(Set<LocalDate> holidays) {
        return new BusinessHoursCalendar(ZoneId.of("UTC"), Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
                LocalTime.of(9, 0), LocalTime.of(17, 0), holidays);
    }

    private static ServiceTicketHistoryEntry history(int number, String key, String type,
                                                     ServiceTicketState from, ServiceTicketState to,
                                                     String detail, String actor) {
        return new ServiceTicketHistoryEntry(number, key, type, from, to, detail, actor, OPENED_AT);
    }

    private static WarrantyCoverageResult coverage(long orderId, long shipmentId, String serial,
                                                   String issueCode, LocalDate openedOn) {
        return new WarrantyCoverageResult(WarrantyCoverageStatus.COVERED, orderId, shipmentId, serial,
                issueCode, openedOn, COVERAGE_START, COVERAGE_END);
    }

    private static void assertInvalidTicket(Consumer<TicketValues> change) {
        TicketValues values = new TicketValues();
        change.accept(values);
        assertThrows(IllegalArgumentException.class, values::build);
    }

    private static final class TicketValues {
        private long id = 1;
        private long entityId = 1;
        private String reference = "SRV-1";
        private long assetId = 10;
        private long customerAccountId = 20;
        private String customerReference = "CUST-20";
        private String customerName = "Customer";
        private long skuId = 30;
        private String skuCode = "SKU-30";
        private String skuName = "Equipment";
        private String serialCode = "SERIAL-1";
        private long sourceSalesOrderId = 50;
        private String sourceSalesOrderReference = "SO-50";
        private long sourceShipmentId = 60;
        private String sourceShipmentReference = "SHIP-60";
        private String issueCode = "LEAK";
        private String description = "Reported leak";
        private Instant openedAt = OPENED_AT;
        private LocalDate openedOn = OPENED_ON;
        private ServiceTicketState state = ServiceTicketState.OPEN;
        private WarrantyCoverageResult warrantyCoverage = coverage(sourceSalesOrderId, sourceShipmentId,
                serialCode, issueCode, openedOn);
        private String warrantyEvidenceReference = "WARRANTY-DOC";
        private ServiceSlaPolicy slaPolicy = policy();
        private BusinessHoursCalendar businessHoursCalendar = calendar(Set.of());
        private String slaEvidenceReference = "SLA-DOC";
        private List<ServiceTicketHistoryEntry> history = new ArrayList<>(List.of(
                history(1, "open", "OPENED", null, ServiceTicketState.OPEN, "Ticket opened", "admin")));
        private ServiceTicketSkillSnapshot skillSnapshot = new ServiceTicketSkillSnapshot(
                ServiceTicketSkillSnapshot.MappingStatus.UNRESOLVED, null, List.of());

        private ServiceTicket build() {
            return new ServiceTicket(id, entityId, reference, assetId, customerAccountId, customerReference,
                    customerName, skuId, skuCode, skuName, serialCode, sourceSalesOrderId,
                    sourceSalesOrderReference, sourceShipmentId, sourceShipmentReference, issueCode, description,
                    openedAt, openedOn, state, warrantyCoverage, warrantyEvidenceReference, slaPolicy,
                    businessHoursCalendar, slaEvidenceReference, history, skillSnapshot);
        }
    }
}