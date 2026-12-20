// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.FinancialSourceDrilldown;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuation;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceBillableInvoiceLink;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.ServiceChargeAuthorization;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationRequest;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationService;
import org.kitchensink.erp.service.api.ServicePartConsumption;
import org.kitchensink.erp.service.api.ServicePartConsumptionRequest;
import org.kitchensink.erp.service.api.ServicePartConsumptionService;
import org.kitchensink.erp.service.api.ServicePartLineRequest;
import org.kitchensink.erp.service.api.ServiceSkillMappingEntry;
import org.kitchensink.erp.service.api.ServiceSkillMappingService;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketSkillRequirement;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionConflictException;
import org.kitchensink.erp.workflow.api.ServiceAppointmentBookingRequest;
import org.kitchensink.erp.workflow.api.ServiceAppointmentRelationship;
import org.kitchensink.erp.workflow.api.ServiceAppointmentState;
import org.kitchensink.erp.workflow.api.ServiceAppointmentWorkflowService;
import org.kitchensink.erp.workflow.api.ServiceBillingResult;
import org.kitchensink.erp.workflow.api.ServiceBillingWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceService;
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

/** Verifies appointment release, actual part lineage, mixed billing and durable replay with real Workflow owners. */
@SpringBootTest(classes = ServiceBillingWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QaServicePartsBillingTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final LocalDateTime APPOINTMENT_START = DATE.atTime(11, 0);
    private static final LocalDateTime APPOINTMENT_END = DATE.atTime(13, 0);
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
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private ServiceTicketService tickets;
    @Autowired private InstalledAssetService installedAssets;
    @Autowired private ServiceSkillMappingService skillMappings;
    @Autowired private ServicePartConsumptionService consumptions;
    @Autowired private ServiceChargeAuthorizationService authorizations;
    @Autowired private ServiceBillableWorkService billableWork;
    @Autowired private WorkforceService workforce;
    @Autowired private ServiceAppointmentWorkflowService appointments;
    @Autowired private ServiceBillingWorkflowService billing;
    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private String taxCategory;
    private long customerId;
    private long billingAddressId;
    private long equipmentSkuId;
    private long chargeableSkuId;
    private long coveredSkuId;
    private long warehouseId;
    private long binId;
    private long assetId;
    private long ticketId;
    private long employeeId;

    /** Configures a unique file-H2 database and all owner-module migration locations. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", QaServicePartsBillingTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Exercises the active-appointment conflict, cancellation, mismatch rejection and successful mixed billing. */
    @Test
    void booksQualifiedTechnicianIssuesPartsAndBillsCoveredAndChargeableWorkExactlyOnce() {
        ServiceFixture fixture = createFixture();
        InventoryValuation openingValuation = inventory.valuation(ADMIN, ENTITY_ID, warehouseId);
        assertSkuValuation(openingValuation, chargeableSkuId, "3", "40.00");
        assertSkuValuation(openingValuation, coveredSkuId, "1", "4.00");
        assertMoney("44.00", openingValuation.totalValue());

        ServiceAppointmentRelationship active = appointments.bookServiceAppointment(ADMIN, ENTITY_ID, ticketId,
                new ServiceAppointmentBookingRequest(employeeId, reference("APPOINTMENT"),
                        APPOINTMENT_START, null, APPOINTMENT_END, null));
        assertEquals(ServiceAppointmentState.ACTIVE, active.state());
        assertEquals(ticketId, active.ticketId());
        assertEquals(employeeId, active.employeeId());
        assertEquals(APPOINTMENT_START, active.startsAt());
        assertEquals(APPOINTMENT_END, active.endsAt());
        assertEquals(WorkforceServiceAppointmentStatus.BOOKED,
                workforce.serviceAppointment(ADMIN, ENTITY_ID, active.appointmentId()).status());

        ServiceChargeAuthorization authorization = authorizeMixedParts();
        ServicePartConsumptionRequest partsRequest = partsRequest();
        ServicePartConsumption consumption = consumptions.consumeParts(ADMIN, ENTITY_ID, ticketId, partsRequest);
        assertConsumption(consumption, fixture, openingValuation);
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, ENTITY_ID, ticketId).state());

        ServiceBillableWorkRequest completion = completionRequest(authorization, consumption, "COMPLETE", "1");
        ServiceTicket beforeBlockedCompletion = tickets.ticket(ADMIN, ENTITY_ID, ticketId);
        int invoiceCountBefore = serviceInvoiceCount();
        int journalCountBefore = postedJournalCount();
        assertThrows(ServiceTicketTransitionConflictException.class,
                () -> complete(completion));
        assertEquals(beforeBlockedCompletion.history(), tickets.ticket(ADMIN, ENTITY_ID, ticketId).history());
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, ENTITY_ID, ticketId).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
        assertEquals(journalCountBefore, postedJournalCount());

        ServiceAppointmentRelationship cancelled = appointments.cancelServiceAppointment(ADMIN, ENTITY_ID,
                ticketId, reference("APPOINTMENT-CANCEL"), "Technician released after booking verification");
        assertEquals(ServiceAppointmentState.CANCELLED, cancelled.state());
        assertEquals(2, cancelled.history().size());
        assertEquals(WorkforceServiceAppointmentStatus.CANCELLED,
                workforce.serviceAppointment(ADMIN, ENTITY_ID, active.appointmentId()).status());
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, ENTITY_ID, ticketId).state());

        ServiceBillableWorkRequest mismatched = completionRequest(authorization, consumption, "MISMATCH", "1.01");
        assertThrows(IllegalArgumentException.class, () -> complete(mismatched));
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, ENTITY_ID, ticketId).state());
        assertEquals(invoiceCountBefore, serviceInvoiceCount());
        assertEquals(journalCountBefore, postedJournalCount());
        assertEquals(1, consumptions.history(ADMIN, ENTITY_ID, ticketId, 0, 10).entries().size());
        assertSingleIssue(consumption);

        ServiceBillingResult result = complete(completion);
        assertBillingResult(result, fixture, authorization, consumption, completion);
        assertEquals(result, complete(completion));
        assertEquals(result, billing.serviceBillingResult(ADMIN, ENTITY_ID, result.work().id()));
        assertEquals(result.link(), billableWork.invoiceLink(ADMIN, ENTITY_ID, result.work().id()).orElseThrow());
        assertEquals(1, serviceInvoiceCount(result.work().id()));
        assertEquals(1, postedJournalCount());
        assertSingleIssue(consumption);
        assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS, tickets.ticket(ADMIN, ENTITY_ID, ticketId).state());

        Scenario scenario = new Scenario(fixture, cancelled, partsRequest, consumption,
                completion, result, openingValuation);
        verifyAfterRestart(scenario);
    }

    /** Creates the deterministic customer, installed asset, ticket, qualified worker and FIFO stock layers. */
    private ServiceFixture createFixture() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("WF-FY30"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "WF-FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        customerId = crm.createAccount(ADMIN, ENTITY_ID, reference("CUSTOMER"), "Service parts customer " + suffix,
                AccountType.ORGANIZATION, null, reference("CUSTOMER-ID"), null);
        crm.setCreditStatus(ADMIN, ENTITY_ID, customerId, org.kitchensink.erp.crm.api.CreditStatus.APPROVED);
        billingAddressId = crm.createAddress(ADMIN, ENTITY_ID, customerId, AddressType.BILLING,
                "10 Service Road", "Suite 2", "Rotterdam", "South Holland", "3011AA", "NL");

        String family = reference("FAMILY");
        String category = reference("CATEGORY");
        catalog.createFamily(ADMIN, ENTITY_ID, family, "Service parts family " + suffix);
        catalog.createCategory(ADMIN, ENTITY_ID, category, "Service parts category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, ENTITY_ID) == 0) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        equipmentSkuId = createSku(family, category, "SERVICE-EQUIPMENT", TrackingPolicy.SERIAL);
        chargeableSkuId = createSku(family, category, "CHARGEABLE-PART", TrackingPolicy.BULK);
        coveredSkuId = createSku(family, category, "COVERED-PART", TrackingPolicy.BULK);
        assetId = createInstalledAsset();

        taxCategory = reference("SERVICE-TAX");
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Exclusive Service parts VAT " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20.00"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));

        skillMappings.publishRevision(ADMIN, ENTITY_ID, reference("SKILL-MAP"), List.of(
                new ServiceSkillMappingEntry("MECHANICAL_FAILURE", List.of(
                        new ServiceTicketSkillRequirement("MECH", "INTERMEDIATE")))));
        long teamId = workforce.createTeam(ADMIN, ENTITY_ID, reference("TEAM"), "Service repair team " + suffix);
        employeeId = workforce.createEmployee(ADMIN, ENTITY_ID, teamId, reference("TECHNICIAN"),
                "Qualified Service Technician " + suffix, new BigDecimal("28.0000"), 20);
        workforce.recordSkillAssessment(ADMIN, ENTITY_ID, employeeId, "MECH", "Fictional repair qualification",
                WorkforceSkillLevel.ADVANCED, LocalDate.of(2026, 1, 1), null, reference("SKILL-ASSESSMENT"));
        workforce.scheduleShift(ADMIN, ENTITY_ID, employeeId, DATE.atTime(8, 0), DATE.atTime(17, 0));

        ticketId = tickets.openTicket(ADMIN, ENTITY_ID, new ServiceTicketOpenRequest(reference("TICKET"), assetId,
                "MECHANICAL_FAILURE", "Fictional equipment repair", new ServiceSlaPolicy(Duration.ofHours(8)),
                businessCalendar(), reference("SLA-EVIDENCE"))).id();

        warehouseId = inventory.createWarehouse(ADMIN, ENTITY_ID, reference("WAREHOUSE"),
                "Service parts warehouse " + suffix, null);
        binId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, reference("BIN"), "Main Service parts bin");
        receive(chargeableSkuId, "1", "10.00", DATE.minusDays(2));
        receive(chargeableSkuId, "2", "15.00", DATE.minusDays(1));
        receive(coveredSkuId, "1", "4.00", DATE.minusDays(1));
        return new ServiceFixture(ENTITY_ID, customerId, billingAddressId, assetId, ticketId, employeeId,
                chargeableSkuId, coveredSkuId, warehouseId, binId, taxCategory,
                pricing.taxRule(ADMIN, ENTITY_ID, taxCategory, DATE));
    }

    /** Creates one installed-asset fixture using the same source snapshot as the existing Workflow tests. */
    private long createInstalledAsset() {
        var account = crm.account(ADMIN, ENTITY_ID, customerId);
        var sku = catalog.sku(ADMIN, ENTITY_ID, equipmentSkuId);
        long id = 70_000L + RUN.get();
        String serial = reference("EQUIPMENT");
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive, "
                        + "warranty_evidence_reference, registered_by, registered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, id, reference("ASSET"), customerId, account.reference(), account.name(), equipmentSkuId,
                sku.sku(), sku.name(), serial, 100_000L + RUN.get(), reference("SALES-SOURCE"),
                200_000L + RUN.get(), reference("SHIPMENT-SOURCE"), Date.valueOf(LocalDate.of(2029, 1, 1)),
                Date.valueOf(LocalDate.of(2031, 1, 1)), reference("WARRANTY"), ADMIN.id(),
                "2030-06-15T10:00:00Z");
        jdbc.update("INSERT INTO service_installed_asset_event (entity_id, asset_id, event_number, event_type, "
                        + "detail, actor_id, occurred_at) VALUES (?, ?, 1, 'REGISTERED', ?, ?, ?)",
                ENTITY_ID, id, "Installed-asset prerequisite fixture", ADMIN.id(), "2030-06-15T10:00:00Z");
        assertEquals(id, installedAssets.installedAsset(ADMIN, ENTITY_ID, id).id());
        return id;
    }

    /** Creates and activates one entity-owned catalog product. */
    private long createSku(String family, String category, String description, TrackingPolicy policy) {
        long id = catalog.createProduct(ADMIN, ENTITY_ID, reference("SKU"), description + " " + suffix,
                family, category, "EA", policy, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, id, CatalogLifecycle.ACTIVE);
        return id;
    }

    /** Posts one stock receipt as a deterministic FIFO cost layer. */
    private void receive(long skuId, String quantity, String unitCost, LocalDate receivedOn) {
        long receiptId = inventory.createReceipt(ADMIN, ENTITY_ID, reference("RECEIPT"), binId, receivedOn,
                "Service parts acceptance stock", List.of(new StockItemRequest(skuId, new BigDecimal(quantity),
                        "EA", new BigDecimal(unitCost), null, null, List.of(), "Fictional service stock")));
        inventory.postReceipt(ADMIN, ENTITY_ID, receiptId);
    }

    /** Authorizes one chargeable and one covered part against the ticket and current bill-to address. */
    private ServiceChargeAuthorization authorizeMixedParts() {
        List<ServiceChargeAuthorizationRequest.Line> lines = List.of(
                new ServiceChargeAuthorizationRequest.Line(1, ServiceChargeAuthorizationRequest.LineType.PART,
                        "Chargeable replacement pump", chargeableSkuId, "EA", new BigDecimal("50.00"),
                        ServiceChargeAuthorizationRequest.PriceBasis.NET, "WORK_AUTHORIZATION",
                        reference("PART-RATE"), "REV-1", DATE, taxCategory,
                        ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE, null),
                new ServiceChargeAuthorizationRequest.Line(2, ServiceChargeAuthorizationRequest.LineType.PART,
                        "Warranty-covered service seal", coveredSkuId, "EA", BigDecimal.ZERO, null,
                        null, null, null, null, null,
                        ServiceChargeAuthorizationRequest.Disposition.COVERED, reference("COVERAGE-EVIDENCE")));
        ServiceChargeAuthorizationRequest request = new ServiceChargeAuthorizationRequest(stableKey("AUTH"),
                "WORK_AUTHORIZATION", reference("AUTH-SOURCE"), "REV-1", DATE,
                reference("APPROVAL-EVIDENCE"), billingAddressId, 1, "EUR", lines);
        return authorizations.authorize(ADMIN, ENTITY_ID, ticketId, request);
    }

    /** Requests one charged and one covered part in a single Inventory-owned FIFO issue. */
    private ServicePartConsumptionRequest partsRequest() {
        return new ServicePartConsumptionRequest(stableKey("PARTS"), binId, DATE,
                "Fictional ticket-linked repair parts", List.of(
                new ServicePartLineRequest(chargeableSkuId, BigDecimal.ONE, "EA", null, List.of(),
                        "Chargeable replacement pump"),
                new ServicePartLineRequest(coveredSkuId, BigDecimal.ONE, "EA", null, List.of(),
                        "Warranty-covered service seal")));
    }

    /** Builds service completion lines from the actual Inventory movement-line identities. */
    private ServiceBillableWorkRequest completionRequest(ServiceChargeAuthorization authorization,
                                                         ServicePartConsumption consumption,
                                                         String key, String chargeableQuantity) {
        InventoryMovementLine chargeableLine = movementLineForSku(consumption, chargeableSkuId);
        InventoryMovementLine coveredLine = movementLineForSku(consumption, coveredSkuId);
        return new ServiceBillableWorkRequest(stableKey(key), authorization.id(), reference("COMPLETION-EVIDENCE"),
                DATE, List.of(
                new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal(chargeableQuantity), consumption.id(),
                        chargeableLine.lineNumber()),
                new ServiceBillableWorkRequest.Line(2, 2, BigDecimal.ONE, consumption.id(),
                        coveredLine.lineNumber())));
    }

    /** Confirms the physical issue came from FIFO and retained one movement for both authorized parts. */
    private void assertConsumption(ServicePartConsumption consumption, ServiceFixture fixture,
                                   InventoryValuation openingValuation) {
        assertEquals(ENTITY_ID, consumption.entityId());
        assertEquals(ticketId, consumption.ticketId());
        assertEquals("ISSUE", consumption.inventoryMovement().sourceType());
        assertEquals("POSTED", consumption.inventoryMovement().status());
        assertEquals(2, consumption.inventoryMovement().lines().size());
        InventoryMovementLine chargeableLine = movementLineForSku(consumption, chargeableSkuId);
        InventoryMovementLine coveredLine = movementLineForSku(consumption, coveredSkuId);
        assertTrue(chargeableLine.lineNumber() != coveredLine.lineNumber());
        assertMoney("1", chargeableLine.quantity());
        assertMoney("10.00", chargeableLine.extendedCost());
        assertMoney("1", coveredLine.quantity());
        assertMoney("4.00", coveredLine.extendedCost());
        assertEquals(consumption.inventoryMovementId(), consumption.inventoryMovement().id());
        assertEquals(1, consumptions.history(ADMIN, ENTITY_ID, ticketId, 0, 10).entries().size());
        assertSingleIssue(consumption);

        InventoryValuation afterIssue = inventory.valuation(ADMIN, ENTITY_ID, fixture.warehouseId());
        assertSkuValuation(afterIssue, chargeableSkuId, "2", "30.00");
        assertSkuValuation(afterIssue, coveredSkuId, "0", "0.00");
        assertMoney("14.00", openingValuation.totalValue().subtract(afterIssue.totalValue()));
        assertMoney("14.00", chargeableLine.extendedCost().add(coveredLine.extendedCost()));
    }

    /** Checks one persisted movement for the Service consumption's exact Inventory reference. */
    private void assertSingleIssue(ServicePartConsumption consumption) {
        List<InventoryMovement> movements = inventory.searchMovements(ADMIN, ENTITY_ID,
                consumption.inventoryReference(), 0, 10).entries().stream()
                .filter(movement -> movement.reference().equals(consumption.inventoryReference())).toList();
        assertEquals(1, movements.size());
        assertEquals(consumption.inventoryMovementId(), movements.getFirst().id());
    }

    /** Verifies completion, mixed authorization, invoice, tax rule, journal and line-level source links. */
    private void assertBillingResult(ServiceBillingResult result, ServiceFixture fixture,
                                     ServiceChargeAuthorization authorization,
                                     ServicePartConsumption consumption,
                                     ServiceBillableWorkRequest request) {
        assertEquals(ServiceBillableWork.Outcome.MIXED, result.work().outcome());
        assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS, result.work().ticket().state());
        assertEquals(authorization, result.work().authorization());
        assertEquals(request.requestKey(), result.work().requestKey());
        assertEquals(2, result.work().lines().size());
        ServiceBillableWork.Line chargedWork = result.work().lines().getFirst();
        ServiceBillableWork.Line coveredWork = result.work().lines().get(1);
        InventoryMovementLine chargedMovementLine = movementLineForSku(consumption, chargeableSkuId);
        InventoryMovementLine coveredMovementLine = movementLineForSku(consumption, coveredSkuId);
        assertEquals(1, chargedWork.lineNumber());
        assertEquals(1, chargedWork.authorizationLineNumber());
        assertMoney("1", chargedWork.actualQuantity());
        assertMoney("50.00", chargedWork.extendedAmount());
        assertEquals("EA", chargedWork.unitCode());
        assertEquals(consumption.id(), chargedWork.servicePartConsumptionId());
        assertEquals(consumption.inventoryMovementId(), chargedWork.inventoryMovementId());
        assertEquals(chargedMovementLine.lineNumber(), chargedWork.inventoryMovementLineNumber());
        assertEquals(chargeableSkuId, chargedWork.catalogSkuId());
        assertEquals(2, coveredWork.lineNumber());
        assertEquals(2, coveredWork.authorizationLineNumber());
        assertMoney("1", coveredWork.actualQuantity());
        assertMoney("0.00", coveredWork.extendedAmount());
        assertEquals("EA", coveredWork.unitCode());
        assertEquals(consumption.id(), coveredWork.servicePartConsumptionId());
        assertEquals(consumption.inventoryMovementId(), coveredWork.inventoryMovementId());
        assertEquals(coveredMovementLine.lineNumber(), coveredWork.inventoryMovementLineNumber());
        assertEquals(coveredSkuId, coveredWork.catalogSkuId());
        assertEquals(ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE,
                result.work().authorization().lines().getFirst().disposition());
        assertEquals(ServiceChargeAuthorizationRequest.Disposition.COVERED,
                result.work().authorization().lines().get(1).disposition());

        assertTrue(result.invoiced());
        ReceivableInvoice invoice = result.invoice();
        assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status());
        assertEquals(ReceivableInvoiceSourceType.SERVICE, invoice.sourceType());
        assertEquals("SERVICE:" + result.work().id(), result.work().sourceKey());
        assertEquals(result.work().sourceKey(), invoice.sourceKey());
        assertEquals(fixture.customerId(), invoice.accountId());
        assertEquals(DATE, invoice.invoiceDate());
        assertEquals("EUR", invoice.currency());
        assertMoney("50.00", invoice.netAmount());
        assertMoney("10.00", invoice.taxAmount());
        assertMoney("60.00", invoice.grossAmount());
        assertMoney("60.00", invoice.openBalance());
        assertEquals(1, invoice.lines().size());
        ReceivableInvoiceLine invoiceLine = invoice.lines().getFirst();
        assertEquals(1, invoiceLine.lineNumber());
        assertEquals(chargeableSkuId, invoiceLine.skuId());
        assertEquals("1.000000", invoiceLine.quantity().toPlainString());
        assertMoney("50.00", invoiceLine.unitPrice());
        assertEquals(fixture.taxRule().id(), invoiceLine.taxRuleId());
        assertEquals(fixture.taxCategory(), invoiceLine.taxCategory());
        assertMoney("20.00", invoiceLine.taxRate());
        assertFalse(invoiceLine.taxInclusive());
        assertMoney("50.00", invoiceLine.netAmount());
        assertMoney("10.00", invoiceLine.taxAmount());
        assertMoney("60.00", invoiceLine.grossAmount());

        ServiceBillableInvoiceLink link = result.link();
        assertEquals(ServiceBillableInvoiceLink.Outcome.INVOICED, link.outcome());
        assertEquals("SERVICE:" + result.work().id(), link.sourceKey());
        assertEquals(invoice.id(), link.invoiceId());
        assertEquals("EUR", link.currency());
        assertEquals(DATE, link.invoiceDate());
        assertEquals(1, link.lines().size());
        assertEquals(1, link.lines().getFirst().serviceLineNumber());
        assertEquals(1, link.lines().getFirst().receivableInvoiceLineNumber());
        assertEquals(fixture.taxRule().id(), link.lines().getFirst().taxRuleId());
        assertEquals(invoice.journalId(), assertInvoiceJournal(invoice).id());
    }

    /** Replays both owner commands and checks the same file-H2 state without duplicate effects. */
    private void verifyAfterRestart(Scenario scenario) {
        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                ServiceBillingWorkflowTestApplication.class).web(WebApplicationType.NONE)
                .properties(contextProperties(databaseUrl())).run()) {
            ServiceAppointmentWorkflowService reloadedAppointments =
                    reloaded.getBean(ServiceAppointmentWorkflowService.class);
            ServicePartConsumptionService reloadedConsumptions = reloaded.getBean(ServicePartConsumptionService.class);
            ServiceBillingWorkflowService reloadedBilling = reloaded.getBean(ServiceBillingWorkflowService.class);
            ReceivablesService reloadedReceivables = reloaded.getBean(ReceivablesService.class);
            ServiceBillableWorkService reloadedWork = reloaded.getBean(ServiceBillableWorkService.class);
            InventoryService reloadedInventory = reloaded.getBean(InventoryService.class);
            WorkforceService reloadedWorkforce = reloaded.getBean(WorkforceService.class);
            AccountingService reloadedAccounting = reloaded.getBean(AccountingService.class);

            assertEquals(scenario.cancelledAppointment(), reloadedAppointments.serviceAppointment(
                    ADMIN, ENTITY_ID, scenario.fixture().ticketId()));
            assertEquals(WorkforceServiceAppointmentStatus.CANCELLED,
                    reloadedWorkforce.serviceAppointment(ADMIN, ENTITY_ID,
                            scenario.cancelledAppointment().appointmentId()).status());
            assertEquals(scenario.consumption(), reloadedConsumptions.consumeParts(ADMIN, ENTITY_ID,
                    scenario.fixture().ticketId(), scenario.partsRequest()));
            assertEquals(scenario.billingResult(), reloadedBilling.completeAndBillServiceWork(ADMIN, ENTITY_ID,
                    scenario.fixture().ticketId(), scenario.completionRequest().requestKey(),
                    scenario.completionRequest()));
            assertEquals(scenario.billingResult(), reloadedBilling.serviceBillingResult(
                    ADMIN, ENTITY_ID, scenario.billingResult().work().id()));
            assertEquals(scenario.billingResult().link(), reloadedWork.invoiceLink(ADMIN, ENTITY_ID,
                    scenario.billingResult().work().id()).orElseThrow());
            assertEquals(scenario.billingResult().invoice(), reloadedReceivables.invoice(ADMIN, ENTITY_ID,
                    scenario.billingResult().invoice().id()));
            assertEquals(1, reloadedConsumptions.history(ADMIN, ENTITY_ID,
                    scenario.fixture().ticketId(), 0, 10).entries().size());
            assertEquals(1, reloadedInventory.searchMovements(ADMIN, ENTITY_ID,
                    scenario.consumption().inventoryReference(), 0, 10).entries().size());
            assertEquals(1, reloadedReceivables.searchInvoices(ADMIN, ENTITY_ID,
                    "SV-" + scenario.billingResult().work().id(), ReceivableInvoiceStatus.POSTED, 0, 10)
                    .entries().size());
            assertEquals(1, postedJournalCount(reloadedAccounting));
            assertEquals(scenario.billingResult().invoice().journalId(),
                    assertInvoiceJournal(reloadedAccounting, scenario.billingResult().invoice()).id());
            InventoryValuation finalValuation = reloadedInventory.valuation(
                    ADMIN, ENTITY_ID, scenario.fixture().warehouseId());
            assertSkuValuation(finalValuation, scenario.fixture().chargeableSkuId(), "2", "30.00");
            assertSkuValuation(finalValuation, scenario.fixture().coveredSkuId(), "0", "0.00");
            assertMoney("14.00", scenario.openingValuation().totalValue().subtract(finalValuation.totalValue()));
            assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS, reloaded.getBean(ServiceTicketService.class)
                    .ticket(ADMIN, ENTITY_ID, scenario.fixture().ticketId()).state());
        }
    }

    /** Creates the posted invoice source journal and verifies its exact account-line amounts. */
    private JournalEntry assertInvoiceJournal(ReceivableInvoice invoice) {
        return assertInvoiceJournal(accounting, invoice);
    }

    /** Resolves the durable Service invoice journal and checks AR, revenue and VAT source lines. */
    private JournalEntry assertInvoiceJournal(AccountingService service, ReceivableInvoice invoice) {
        FinancialSourceDrilldown source = service.sourceJournals(ADMIN, ENTITY_ID,
                "CUSTOMER-INVOICE", invoice.reference(), 0, 10);
        assertEquals(1L, source.totalJournalCount());
        assertEquals(1, source.journals().entries().size());
        JournalEntry journal = source.journals().entries().getFirst();
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals("CUSTOMER-INVOICE", journal.sourceType());
        assertEquals(invoice.reference(), journal.sourceReference());
        assertEquals(DATE, journal.journalDate());
        assertEquals(3, journal.lines().size());
        assertJournalLine(service, journal, AccountRole.ACCOUNTS_RECEIVABLE, "60.00", "0.00");
        assertJournalLine(service, journal, AccountRole.REVENUE, "0.00", "50.00");
        assertJournalLine(service, journal, AccountRole.OUTPUT_VAT, "0.00", "10.00");
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney("60.00", debits);
        assertMoney("60.00", credits);
        return journal;
    }

    /** Asserts one journal line against an entity's mapped account role. */
    private void assertJournalLine(AccountingService service, JournalEntry journal, AccountRole role,
                                   String debit, String credit) {
        long accountId = service.requireMappedAccount(ADMIN, ENTITY_ID, role).id();
        JournalLine line = journal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElseThrow();
        assertMoney(debit, line.debit());
        assertMoney(credit, line.credit());
    }

    /** Returns the issue line for one SKU from the immutable movement snapshot. */
    private static InventoryMovementLine movementLineForSku(ServicePartConsumption consumption, long skuId) {
        return consumption.inventoryMovement().lines().stream()
                .filter(line -> line.skuId() == skuId).findFirst().orElseThrow();
    }

    /** Asserts one SKU's remaining FIFO quantity and extended value in a valuation snapshot. */
    private static void assertSkuValuation(InventoryValuation valuation, long skuId,
                                          String quantity, String value) {
        var row = valuation.rows().stream().filter(candidate -> candidate.skuId() == skuId).findFirst().orElse(null);
        assertMoney(quantity, row == null ? BigDecimal.ZERO : row.quantity());
        assertMoney(value, row == null ? BigDecimal.ZERO : row.value());
    }

    /** Counts Service-sourced invoices in the isolated entity. */
    private int serviceInvoiceCount() {
        return receivables.searchInvoices(ADMIN, ENTITY_ID, "SV-", null, 0, 100).entries().size();
    }

    /** Counts posted journals in this isolated Workflow test entity. */
    private int postedJournalCount() {
        return postedJournalCount(accounting);
    }

    /** Counts posted journals through the supplied Accounting owner. */
    private static int postedJournalCount(AccountingService service) {
        return service.searchJournals(ADMIN, ENTITY_ID, "", JournalStatus.POSTED, 0, 100).entries().size();
    }

    /** Counts posted invoices for one completed Service source. */
    private int serviceInvoiceCount(long billableWorkId) {
        return receivables.searchInvoices(ADMIN, ENTITY_ID, "SV-" + billableWorkId,
                ReceivableInvoiceStatus.POSTED, 0, 10).entries().size();
    }

    /** Dispatches the exact request through the public Workflow billing operation. */
    private ServiceBillingResult complete(ServiceBillableWorkRequest request) {
        return billing.completeAndBillServiceWork(ADMIN, ENTITY_ID, ticketId, request.requestKey(), request);
    }

    /** Creates the fixed weekdays and local service hours captured by the ticket. */
    private static BusinessHoursCalendar businessCalendar() {
        return new BusinessHoursCalendar(ZoneId.of("UTC"), Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of());
    }

    /** Compares decimals numerically, independent of persistence scale. */
    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    /** Builds the deterministic H2 file URL used by both application contexts. */
    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("qa-service-parts-billing").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }

    /** Reopens the same database with the existing Workflow owner configuration. */
    private static String[] contextProperties(String url) {
        return new String[]{"spring.datasource.url=" + url, "spring.datasource.username=sa",
                "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off"};
    }

    /** Creates a bounded fictional reference unique to this temporary database. */
    private String reference(String prefix) {
        return prefix + "-" + suffix + "-" + REFERENCE.incrementAndGet();
    }

    /** Creates a stable UUID key for requests replayed through the real owners. */
    private String stableKey(String value) {
        return UUID.nameUUIDFromBytes((suffix + "-" + value).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private record ServiceFixture(long entityId, long customerId, long billingAddressId, long assetId,
                                  long ticketId, long employeeId, long chargeableSkuId, long coveredSkuId,
                                  long warehouseId, long binId, String taxCategory, PricingTaxRule taxRule) {}

    private record Scenario(ServiceFixture fixture, ServiceAppointmentRelationship cancelledAppointment,
                            ServicePartConsumptionRequest partsRequest, ServicePartConsumption consumption,
                            ServiceBillableWorkRequest completionRequest, ServiceBillingResult billingResult,
                            InventoryValuation openingValuation) {}
}