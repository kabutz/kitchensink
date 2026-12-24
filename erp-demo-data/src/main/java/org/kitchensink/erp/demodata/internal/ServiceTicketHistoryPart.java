// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetPage;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.service.loader.ServiceTicketLoaderService;

/** Adds explicitly dated diagnostic tickets for the three companies' delivered serial assets. */
public final class ServiceTicketHistoryPart implements DemoPart {
    private static final String ISSUE_CODE = "MECHANICAL_FAILURE";
    private static final ServiceSlaPolicy SLA = new ServiceSlaPolicy(Duration.ofHours(8));
    private static final Set<DayOfWeek> WORKING_DAYS = Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
    private static final List<Company> COMPANIES = List.of(
            new Company("DEMO-MFG", "MFG"),
            new Company("DEMO-WHOLESALE", "WHL"),
            new Company("DEMO-RETAIL", "RTL"));

    private final PlatformService platform;
    private final InstalledAssetService installedAssets;
    private final ServiceTicketLoaderService tickets;

    /** Creates the deterministic Service history part using only the owner modules' public reads and writes. */
    public ServiceTicketHistoryPart(PlatformService platform, InstalledAssetService installedAssets,
                                    ServiceTicketLoaderService tickets) {
        this.platform = platform;
        this.installedAssets = installedAssets;
        this.tickets = tickets;
    }

    @Override
    public String key() {
        return "service-ticket-history";
    }

    @Override
    public String title() {
        return "Dated Service ticket history";
    }

    @Override
    public DemoCounts load(DemoLoadContext context) {
        List<LegalEntity> entities = platform.legalEntities(context.actor());
        Map<String, LegalEntity> entitiesByCode = new HashMap<>();
        Map<String, Map<ServiceTicketState, ServiceTicket>> examplesByCompany = new HashMap<>();
        int ticketCount = 0;
        for (int companyIndex = 0; companyIndex < COMPANIES.size(); companyIndex++) {
            Company company = COMPANIES.get(companyIndex);
            LegalEntity entity = entities.stream().filter(candidate -> candidate.code().equals(company.entityCode()))
                    .findFirst().orElseThrow(() -> new IllegalStateException(
                            "Demo legal entity is missing: " + company.entityCode()));
            entitiesByCode.put(company.entityCode(), entity);
            ZoneId zone = ZoneId.of(platform.entityTimeZone(context.actor(), entity.id()));
            BusinessHoursCalendar calendar = new BusinessHoursCalendar(zone, WORKING_DAYS,
                    LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of());
            List<InstalledAsset> assets = installedAssets(context.actor(), entity.id());
            int companyTicketCount = DemoTargets.share(context.profile().targets().serviceTickets(), companyIndex);
            if (companyTicketCount > 0 && assets.isEmpty()) {
                throw new IllegalStateException("Delivered serial assets are missing for " + company.entityCode());
            }
            Map<ServiceTicketState, ServiceTicket> companyExamples = new EnumMap<>(ServiceTicketState.class);
            for (int ticketNumber = 0; ticketNumber < companyTicketCount; ticketNumber++) {
                ServiceTicketState intendedState = intendedState(context.profile(), companyIndex, ticketNumber);
                InstalledAsset asset = assets.get(ticketNumber % assets.size());
                LocalDate openedOn = openedOn(context, asset, companyIndex, ticketNumber);
                String requestKey = requestKey(company.code(), ticketNumber + 1);
                ServiceTicket ticket = tickets.openTicketAsOf(context.actor(), entity.id(),
                        new ServiceTicketOpenRequest(requestKey, asset.id(), ISSUE_CODE,
                                "Customer reports recurring mechanical noise from the installed unit.", SLA, calendar,
                                "DEMO-SERVICE-SLA-" + company.code()), openedOn);
                ticket = applyState(context, entity.id(), ticket, requestKey, intendedState, openedOn);
                if (ticket.state() != intendedState) {
                    throw new IllegalStateException("Service ticket did not reach its intended state: " + requestKey);
                }
                companyExamples.putIfAbsent(intendedState, ticket);
                ticketCount++;
            }
            examplesByCompany.put(company.entityCode(), companyExamples);
        }

        addScenario(context, entitiesByCode, examplesByCompany, "DEMO-MFG", ServiceTicketState.OPEN,
                "Manufacturing open service ticket",
                "A delivered serial asset has a date-bounded OPEN diagnostic ticket.");
        addScenario(context, entitiesByCode, examplesByCompany, "DEMO-WHOLESALE", ServiceTicketState.IN_PROGRESS,
                "Wholesale service work in progress",
                "A delivered serial asset has a date-bounded IN_PROGRESS repair.");
        addScenario(context, entitiesByCode, examplesByCompany, "DEMO-RETAIL", ServiceTicketState.WAITING_FOR_PARTS,
                "Retail service repair waiting for parts",
                "A delivered serial asset is WAITING_FOR_PARTS; Service has reserved no stock.");
        addScenario(context, entitiesByCode, examplesByCompany, "DEMO-MFG", ServiceTicketState.COMPLETED_NO_PARTS,
                "Manufacturing completed service ticket",
                "A date-bounded no-parts diagnostic is COMPLETED_NO_PARTS with no invoice or ledger posting.");
        return DemoCounts.forServiceTickets(ticketCount);
    }

    private List<InstalledAsset> installedAssets(Actor actor, long entityId) {
        List<InstalledAsset> result = new ArrayList<>();
        for (int page = 0; ; page++) {
            InstalledAssetPage assets = installedAssets.searchInstalledAssets(actor, entityId, null, page, 100);
            result.addAll(assets.entries());
            if (!assets.hasNext()) {
                break;
            }
        }
        return result.stream().sorted(Comparator.comparingLong(InstalledAsset::id)).toList();
    }

    private static ServiceTicketState intendedState(DemoProfile profile, int companyIndex, int ticketNumber) {
        if (profile.testOnly()) {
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

    private static LocalDate openedOn(DemoLoadContext context, InstalledAsset asset,
                                     int companyIndex, int ticketNumber) {
        LocalDate firstDate = asset.snapshot().coverageStartsOn().isBefore(context.historyStartsOn())
                ? context.historyStartsOn() : asset.snapshot().coverageStartsOn();
        LocalDate lastDate = context.endDate().minusDays(1);
        if (lastDate.isBefore(firstDate)) {
            throw new IllegalStateException("Installed asset is outside the Service ticket history window.");
        }
        long dateCount = ChronoUnit.DAYS.between(firstDate, lastDate) + 1;
        long offset = Math.floorMod(ticketNumber * 17L + companyIndex * 31L, dateCount);
        return firstDate.plusDays(offset);
    }

    private ServiceTicket applyState(DemoLoadContext context, long entityId, ServiceTicket ticket, String requestKey,
                                     ServiceTicketState intendedState, LocalDate openedOn) {
        if (intendedState == ServiceTicketState.OPEN) {
            return ticket;
        }
        ticket = transition(context, entityId, ticket.id(), requestKey + "/START", ServiceTicketCommand.START_WORK,
                "Diagnostic work started.", openedOn, 1);
        if (intendedState == ServiceTicketState.IN_PROGRESS) {
            return ticket;
        }
        if (intendedState == ServiceTicketState.WAITING_FOR_PARTS) {
            return transition(context, entityId, ticket.id(), requestKey + "/WAIT", ServiceTicketCommand.WAIT_FOR_PARTS,
                    "Waiting for an external replacement part; no stock is reserved.", openedOn, 2);
        }
        return transition(context, entityId, ticket.id(), requestKey + "/COMPLETE",
                ServiceTicketCommand.COMPLETE_NO_PARTS, "Diagnostic work completed without parts.", openedOn, 2);
    }

    private ServiceTicket transition(DemoLoadContext context, long entityId, long ticketId, String requestKey,
                                     ServiceTicketCommand command, String detail, LocalDate openedOn,
                                     int daysAfterOpening) {
        LocalDate latestDate = context.endDate().minusDays(1);
        long availableDays = Math.max(0, ChronoUnit.DAYS.between(openedOn, latestDate));
        LocalDate businessDate = openedOn.plusDays(Math.min(daysAfterOpening, availableDays));
        return tickets.transitionAsOf(context.actor(), entityId, ticketId,
                new ServiceTicketTransitionRequest(requestKey, command, detail), businessDate);
    }

    private static String requestKey(String companyCode, int ticketNumber) {
        return "DEMO-SRV-HIST-" + companyCode + "-" + String.format(java.util.Locale.ROOT, "%05d", ticketNumber);
    }

    private static void addScenario(DemoLoadContext context, Map<String, LegalEntity> entitiesByCode,
                                    Map<String, Map<ServiceTicketState, ServiceTicket>> examplesByCompany,
                                    String entityCode, ServiceTicketState state, String title, String expected) {
        ServiceTicket ticket = examplesByCompany.get(entityCode).get(state);
        if (ticket == null) {
            throw new IllegalStateException("Service ticket scenario example is missing: " + entityCode + " " + state);
        }
        context.scenarioSink().accept(new DemoScenario(0, entitiesByCode.get(entityCode).id(), title, expected,
                "/service/tickets/" + ticket.id()));
    }

    private record Company(String entityCode, String code) {}
}