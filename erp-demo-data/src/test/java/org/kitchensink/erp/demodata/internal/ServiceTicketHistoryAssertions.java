// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;

/** Verifies date-bounded Service tickets, state distribution, installed-asset lineage and discoverable links. */
final class ServiceTicketHistoryAssertions {
    private static final List<String> COMPANY_CODES = List.of("DEMO-MFG", "DEMO-WHOLESALE", "DEMO-RETAIL");

    private ServiceTicketHistoryAssertions() {}

    /** Checks all loaded ticket history through the public Service and Platform APIs.
     * @param actor administrator reading the fixture
     * @param run completed demo run
     * @param platform entity owner
     * @param installedAssets Service asset owner
     * @param tickets Service ticket owner
     * @return deterministic per-company count and sample-reference summaries
     */
    static List<String> assertHistory(Actor actor, DemoRun run, PlatformService platform,
                                      InstalledAssetService installedAssets, ServiceTicketService tickets) {
        Map<String, LegalEntity> entities = new HashMap<>();
        int total = 0;
        List<String> summaries = new ArrayList<>();
        for (int companyIndex = 0; companyIndex < COMPANY_CODES.size(); companyIndex++) {
            String companyCode = COMPANY_CODES.get(companyIndex);
            LegalEntity entity = platform.legalEntities(actor).stream()
                    .filter(candidate -> candidate.code().equals(companyCode)).findFirst().orElseThrow();
            entities.put(companyCode, entity);
            int expectedCount = DemoTargets.share(run.profile().targets().serviceTickets(), companyIndex);
            Map<ServiceTicketState, Long> expectedCounts = expectedStateCounts(run, companyIndex, expectedCount);
            Map<ServiceTicketState, Long> actualCounts = new EnumMap<>(ServiceTicketState.class);
            tickets.ticketCountsByState(actor, entity.id()).forEach(row -> actualCounts.put(row.state(), row.count()));
            assertEquals(expectedCounts, actualCounts, companyCode + " ticket states");
            assertEquals(expectedCount, actualCounts.values().stream().mapToLong(Long::longValue).sum(), companyCode);

            Map<Long, InstalledAsset> assetCache = new HashMap<>();
            Map<ServiceTicketState, ServiceTicket> sampleTickets = new EnumMap<>(ServiceTicketState.class);
            int found = 0;
            for (int pageNumber = 0; ; pageNumber++) {
                var page = tickets.searchTickets(actor, entity.id(), null, null, pageNumber, 100);
                for (ServiceTicket ticket : page.entries()) {
                    found++;
                    assertEquals(entity.id(), ticket.entityId());
                    assertEquals("MECHANICAL_FAILURE", ticket.issueCode(), ticket.reference());
                    assertFalse(ticket.openedOn().isBefore(run.historyStartsOn()), ticket.reference());
                    assertFalse(ticket.openedOn().isAfter(run.endDate()), ticket.reference());
                    InstalledAsset asset = assetCache.computeIfAbsent(ticket.assetId(),
                            id -> installedAssets.installedAsset(actor, entity.id(), id));
                    assertEquals(entity.id(), asset.snapshot().entityId(), ticket.reference());
                    assertEquals(ticket.serialCode(), asset.snapshot().serialCode(), ticket.reference());
                    assertEquals(asset.snapshot().sourceSalesOrderId(), ticket.sourceSalesOrderId(), ticket.reference());
                    assertEquals(asset.snapshot().sourceShipmentId(), ticket.sourceShipmentId(), ticket.reference());
                    assertEquals(asset.warrantyEvidenceReference(), ticket.warrantyEvidenceReference(), ticket.reference());
                    assertEquals(ticket.openedOn(), ticket.warrantyCoverage().ticketOpenedOn(), ticket.reference());
                    assertFalse(ticket.openedOn().isBefore(asset.snapshot().coverageStartsOn()), ticket.reference());
                    assertTicketHistory(run, ticket);
                    sampleTickets.putIfAbsent(ticket.state(), ticket);
                }
                if (!page.hasNext()) {
                    break;
                }
            }
            assertEquals(expectedCount, found, companyCode + " ticket records");
            total += found;
            summaries.add(companyCode + ": " + found + " Service tickets; " + sampleReferences(sampleTickets));
        }
        assertEquals(run.serviceTickets(), total);
        assertEquals(run.profile().targets().serviceTickets(), total);
        assertScenario(actor, run, tickets, entities, "Manufacturing open service ticket", "DEMO-MFG",
                ServiceTicketState.OPEN);
        assertScenario(actor, run, tickets, entities, "Wholesale service work in progress", "DEMO-WHOLESALE",
                ServiceTicketState.IN_PROGRESS);
        assertScenario(actor, run, tickets, entities, "Retail service repair waiting for parts", "DEMO-RETAIL",
                ServiceTicketState.WAITING_FOR_PARTS);
        assertScenario(actor, run, tickets, entities, "Manufacturing completed service ticket", "DEMO-MFG",
                ServiceTicketState.COMPLETED_NO_PARTS);
        return List.copyOf(summaries);
    }

    private static Map<ServiceTicketState, Long> expectedStateCounts(DemoRun run, int companyIndex, int count) {
        Map<ServiceTicketState, Long> result = new EnumMap<>(ServiceTicketState.class);
        for (ServiceTicketState state : ServiceTicketState.values()) {
            result.put(state, 0L);
        }
        for (int ticketNumber = 0; ticketNumber < count; ticketNumber++) {
            result.compute(expectedState(run, companyIndex, ticketNumber), (state, value) -> value + 1);
        }
        return result;
    }

    private static ServiceTicketState expectedState(DemoRun run, int companyIndex, int ticketNumber) {
        if (run.profile().testOnly()) {
            if (companyIndex == 0) {
                return ticketNumber == 0 ? ServiceTicketState.OPEN : ServiceTicketState.COMPLETED_NO_PARTS;
            }
            return companyIndex == 1 ? ServiceTicketState.IN_PROGRESS : ServiceTicketState.WAITING_FOR_PARTS;
        }
        return switch (Math.floorMod(companyIndex + ticketNumber, 4)) {
            case 0 -> ServiceTicketState.OPEN;
            case 1 -> ServiceTicketState.IN_PROGRESS;
            case 2 -> ServiceTicketState.WAITING_FOR_PARTS;
            default -> ServiceTicketState.COMPLETED_NO_PARTS;
        };
    }

    private static void assertTicketHistory(DemoRun run, ServiceTicket ticket) {
        List<String> eventTypes = switch (ticket.state()) {
            case OPEN -> List.of("OPENED");
            case IN_PROGRESS -> List.of("OPENED", ServiceTicketCommand.START_WORK.name());
            case WAITING_FOR_PARTS -> List.of("OPENED", ServiceTicketCommand.START_WORK.name(),
                    ServiceTicketCommand.WAIT_FOR_PARTS.name());
            case COMPLETED_NO_PARTS -> List.of("OPENED", ServiceTicketCommand.START_WORK.name(),
                    ServiceTicketCommand.COMPLETE_NO_PARTS.name());
            default -> throw new AssertionError("Unexpected demo ticket state: " + ticket.state());
        };
        assertEquals(eventTypes, ticket.history().stream().map(entry -> entry.eventType()).toList(), ticket.reference());
        LocalDate previousDate = null;
        for (int index = 0; index < ticket.history().size(); index++) {
            var event = ticket.history().get(index);
            assertEquals(index + 1, event.eventNumber(), ticket.reference());
            LocalDate businessDate = event.businessDate().orElseThrow();
            assertFalse(businessDate.isBefore(ticket.openedOn()), ticket.reference());
            assertFalse(businessDate.isBefore(run.historyStartsOn()), ticket.reference());
            assertFalse(businessDate.isAfter(run.endDate()), ticket.reference());
            if (previousDate != null) {
                assertFalse(businessDate.isBefore(previousDate), ticket.reference());
            }
            previousDate = businessDate;
        }
        assertEquals(ticket.state(), ticket.history().getLast().toState(), ticket.reference());
    }

    private static String sampleReferences(Map<ServiceTicketState, ServiceTicket> samples) {
        return samples.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue().reference())
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static void assertScenario(Actor actor, DemoRun run, ServiceTicketService tickets,
                                       Map<String, LegalEntity> entities, String title,
                                       String companyCode, ServiceTicketState expectedState) {
        DemoScenario scenario = run.scenarios().stream().filter(candidate -> candidate.title().equals(title))
                .findFirst().orElseThrow();
        long entityId = entities.get(companyCode).id();
        assertEquals(entityId, scenario.entityId(), title);
        String prefix = "/service/tickets/";
        assertTrue(scenario.path().startsWith(prefix), scenario.path());
        long ticketId = Long.parseLong(scenario.path().substring(prefix.length()));
        assertEquals(expectedState, tickets.ticket(actor, entityId, ticketId).state(), title);
    }
}