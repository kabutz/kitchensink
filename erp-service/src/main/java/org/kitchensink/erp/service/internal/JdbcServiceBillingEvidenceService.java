// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableInvoiceLink;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.ServiceChargeAuthorization;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationRequest;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationService;
import org.kitchensink.erp.service.api.ServicePartConsumption;
import org.kitchensink.erp.service.api.ServicePartConsumptionService;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionGuard;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence for Service-owned charge authorizations and completed-work source evidence. */
public class JdbcServiceBillingEvidenceService
        implements ServiceChargeAuthorizationService, ServiceBillableWorkService,
        ServiceBillingEvidenceAsOfOperations {
    private static final RowMapper<AuthorizationRow> AUTHORIZATION_ROW = (rs, row) -> new AuthorizationRow(
            rs.getLong("entity_id"), rs.getLong("id"), rs.getLong("ticket_id"),
            rs.getLong("customer_account_id"), rs.getString("request_key"),
            rs.getString("payload_fingerprint"), rs.getString("approval_source_type"),
            rs.getString("approval_source_reference"), rs.getString("approval_source_revision"),
            rs.getDate("effective_on").toLocalDate(), rs.getString("approval_evidence_reference"),
            rs.getLong("billing_address_id"), rs.getInt("billing_address_revision"),
            rs.getString("bill_to_line1"), rs.getString("bill_to_line2"), rs.getString("bill_to_city"),
            rs.getString("bill_to_region"), rs.getString("bill_to_postal_code"),
            rs.getString("bill_to_country_code"), rs.getString("currency"), rs.getString("approved_by"),
            Instant.parse(rs.getString("approved_at")));
    private static final RowMapper<AuthorizationLineRow> AUTHORIZATION_LINE_ROW = (rs, row) ->
            new AuthorizationLineRow(rs.getInt("line_number"),
                    ServiceChargeAuthorizationRequest.LineType.valueOf(rs.getString("line_type")),
                    rs.getString("description"), nullableLong(rs, "catalog_sku_id"), rs.getString("unit_code"),
                    new java.math.BigDecimal(rs.getString("approved_unit_rate")), nullableString(rs, "price_basis"),
                    nullableString(rs, "rate_source_type"), nullableString(rs, "rate_source_reference"),
                    nullableString(rs, "rate_source_revision"), nullableDate(rs, "rate_effective_on"),
                    nullableString(rs, "tax_category"),
                    ServiceChargeAuthorizationRequest.Disposition.valueOf(rs.getString("disposition")),
                    nullableString(rs, "disposition_evidence_reference"));
    private static final RowMapper<WorkRow> WORK_ROW = (rs, row) -> new WorkRow(rs.getLong("entity_id"),
            rs.getLong("id"), rs.getLong("ticket_id"), rs.getLong("authorization_id"),
            rs.getString("request_key"), rs.getString("payload_fingerprint"),
            rs.getString("completion_evidence_reference"), rs.getDate("invoice_date").toLocalDate(),
            rs.getString("recorded_by"), Instant.parse(rs.getString("completed_at")),
            Optional.ofNullable(nullableDate(rs, "performed_on")));
    private static final RowMapper<WorkLineRow> WORK_LINE_ROW = (rs, row) -> new WorkLineRow(
            rs.getInt("line_number"), rs.getInt("authorization_line_number"),
            new java.math.BigDecimal(rs.getString("actual_quantity")),
            new java.math.BigDecimal(rs.getString("extended_amount")),
            nullableLong(rs, "service_part_consumption_id"), nullableLong(rs, "inventory_movement_id"),
            nullableInteger(rs, "movement_line_number"));
    private static final RowMapper<InvoiceLinkRow> INVOICE_LINK_ROW = (rs, row) -> new InvoiceLinkRow(
            rs.getLong("entity_id"), rs.getLong("billable_work_id"), rs.getLong("id"),
            rs.getString("source_key"), ServiceBillableInvoiceLink.Outcome.valueOf(rs.getString("outcome")),
            nullableLong(rs, "receivable_invoice_id"), rs.getString("currency"),
            rs.getDate("invoice_date").toLocalDate(), rs.getString("linked_by"),
            rs.getTimestamp("linked_at").toInstant());
    private static final RowMapper<ServiceBillableInvoiceLink.Line> INVOICE_LINK_LINE_ROW = (rs, row) ->
            new ServiceBillableInvoiceLink.Line(rs.getInt("service_line_number"),
                    rs.getInt("receivable_line_number"), rs.getLong("tax_rule_id"));

    private final JdbcTemplate jdbc;
    private final ServiceEntityWriteLock entityWriteLock;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final ServiceTicketService tickets;
    private final ServiceTicketAsOfOperations ticketAsOfOperations;
    private final ServicePartConsumptionService parts;
    private final Clock clock;
    private final ObjectProvider<ServiceTicketTransitionGuard> transitionGuards;

    /** Creates the Service billing-evidence adapter over existing public contracts.
     * @param jdbc transaction-aware Service persistence
     * @param entityWriteLock same-entity Service serialization
     * @param platform entity access, functional currency and shared audit
     * @param crm current entity/customer billing-address reads
     * @param catalog same-entity SKU and base-unit reads
     * @param tickets ticket snapshots and guarded completion commands
     * @param parts posted Service-linked Inventory issue snapshots
     * @param ticketAsOfOperations internal dated ticket commands
     * @param clock approval and completion timestamp source
     */
    public JdbcServiceBillingEvidenceService(JdbcTemplate jdbc, ServiceEntityWriteLock entityWriteLock,
                                             PlatformService platform, CrmService crm, CatalogService catalog,
                                             ServiceTicketService tickets, ServicePartConsumptionService parts,
                                             ServiceTicketAsOfOperations ticketAsOfOperations, Clock clock) {
        this(jdbc, entityWriteLock, platform, crm, catalog, tickets, parts, ticketAsOfOperations, clock, null);
    }

    /** Creates the adapter with an optional ticket transition guard checked before completion evidence is written.
     * @param jdbc transaction-aware Service persistence
     * @param entityWriteLock same-entity Service serialization
     * @param platform entity access, functional currency and shared audit
     * @param crm current entity/customer billing-address reads
     * @param catalog same-entity SKU and base-unit reads
     * @param tickets ticket snapshots and guarded completion commands
     * @param parts posted Service-linked Inventory issue snapshots
     * @param ticketAsOfOperations internal dated ticket commands
     * @param clock approval and completion timestamp source
     * @param transitionGuards optional guard provider; {@code null} or an empty provider keeps Service-only behavior
     */
    public JdbcServiceBillingEvidenceService(JdbcTemplate jdbc, ServiceEntityWriteLock entityWriteLock,
                                             PlatformService platform, CrmService crm, CatalogService catalog,
                                             ServiceTicketService tickets, ServicePartConsumptionService parts,
                                             ServiceTicketAsOfOperations ticketAsOfOperations, Clock clock,
                                             ObjectProvider<ServiceTicketTransitionGuard> transitionGuards) {
        this.transitionGuards = transitionGuards;
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.entityWriteLock = Objects.requireNonNull(entityWriteLock, "entityWriteLock");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.crm = Objects.requireNonNull(crm, "crm");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.tickets = Objects.requireNonNull(tickets, "tickets");
        this.ticketAsOfOperations = Objects.requireNonNull(ticketAsOfOperations, "ticketAsOfOperations");
        this.parts = Objects.requireNonNull(parts, "parts");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceChargeAuthorization authorize(Actor actor, long entityId, long ticketId,
                                                ServiceChargeAuthorizationRequest request) {
        Objects.requireNonNull(request, "request");
        requireWrite(actor, entityId);
        requirePositive(ticketId, "Service ticket");
        entityWriteLock.lock(entityId);

        String fingerprint = authorizationFingerprint(entityId, ticketId, request);
        Long existingId = findId("SELECT id FROM service_charge_authorization WHERE entity_id = ? AND request_key = ?",
                entityId, request.requestKey());
        if (existingId != null) {
            AuthorizationRow existing = findAuthorizationRow(entityId, existingId);
            if (existing.ticketId() != ticketId || !existing.payloadFingerprint().equals(fingerprint)) {
                throw new IllegalArgumentException("Service authorization key was reused with different details.");
            }
            return assembleAuthorization(existing);
        }

        ServiceTicket ticket = tickets.ticket(actor, entityId, ticketId);
        if (ticket.state() == ServiceTicketState.CANCELLED
                || ticket.state() == ServiceTicketState.COMPLETED_NO_PARTS
                || ticket.state() == ServiceTicketState.COMPLETED_WITH_PARTS) {
            throw new IllegalArgumentException("A completed or cancelled Service ticket cannot be authorized.");
        }
        String functionalCurrency = platform.legalEntity(actor, entityId).currency();
        if (!functionalCurrency.equals(request.currency())) {
            throw new IllegalArgumentException("Service charge currency must equal the entity functional currency.");
        }
        ServiceChargeAuthorization.BillTo billTo = billingAddress(actor, entityId, ticket, request);
        validateAuthorizationLines(actor, entityId, request);

        Instant approvedAt = clock.instant();
        long authorizationId = insertAuthorization(actor, entityId, ticketId, ticket.customerAccountId(), request,
                billTo, fingerprint, approvedAt);
        insertAuthorizationLines(entityId, authorizationId, request.lines());
        platform.recordAuditEvent(actor, "Authorized Service charge evidence for ticket " + ticket.reference());
        return assembleAuthorization(findAuthorizationRow(entityId, authorizationId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ServiceChargeAuthorization authorization(Actor actor, long entityId, long authorizationId) {
        requireRead(actor, entityId);
        requirePositive(authorizationId, "Service authorization");
        return assembleAuthorization(findAuthorizationRow(entityId, authorizationId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceBillableWork recordCompletion(Actor actor, long entityId, long ticketId,
                                               ServiceBillableWorkRequest request) {
        return recordCompletion(actor, entityId, ticketId, request, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceBillableWork recordCompletionAsOf(Actor actor, long entityId, long ticketId,
                                                    ServiceBillableWorkRequest request, LocalDate performedOn) {
        return recordCompletion(actor, entityId, ticketId, request,
                Objects.requireNonNull(performedOn, "performedOn"));
    }

    private ServiceBillableWork recordCompletion(Actor actor, long entityId, long ticketId,
                                                 ServiceBillableWorkRequest request,
                                                 LocalDate requestedPerformedOn) {
        Objects.requireNonNull(request, "request");
        requireWrite(actor, entityId);
        requirePositive(ticketId, "Service ticket");
        ServiceTicketCommand intendedCompletion = request.lines().stream()
                .anyMatch(line -> line.servicePartConsumptionId() != null)
                ? ServiceTicketCommand.COMPLETE_WITH_PARTS : ServiceTicketCommand.COMPLETE_NO_PARTS;
        JdbcServiceTicketService.assertTransitionAllowed(transitionGuards, actor, entityId, ticketId,
                intendedCompletion);
        entityWriteLock.lock(entityId);

        String fingerprint = requestedPerformedOn == null ? workFingerprint(entityId, ticketId, request)
                : workFingerprint(entityId, ticketId, request, requestedPerformedOn);
        Long existingId = findId("SELECT id FROM service_billable_work WHERE entity_id = ? AND request_key = ?",
                entityId, request.requestKey());
        if (existingId != null) {
            WorkRow existing = findWorkRow(entityId, existingId);
            if (existing.ticketId() != ticketId || existing.authorizationId() != request.authorizationId()
                    || !existing.payloadFingerprint().equals(fingerprint)) {
                throw new IllegalArgumentException("Service completion key was reused with different details.");
            }
            return assembleWork(actor, existing);
        }

        ServiceTicket ticket = tickets.ticket(actor, entityId, ticketId);
        if (ticket.state() != ServiceTicketState.IN_PROGRESS) {
            throw new IllegalArgumentException("Only in-progress Service work can be completed and recorded.");
        }
        ServiceChargeAuthorization authorization = authorization(actor, entityId, request.authorizationId());
        if (authorization.ticketId() != ticketId || authorization.customerAccountId() != ticket.customerAccountId()) {
            throw new IllegalArgumentException("Service authorization belongs to a different ticket customer.");
        }
        if (!platform.legalEntity(actor, entityId).currency().equals(authorization.currency())) {
            throw new IllegalArgumentException("Authorized currency no longer matches the entity functional currency.");
        }
        if (request.invoiceDate().isBefore(authorization.effectiveOn())) {
            throw new IllegalArgumentException("Invoice date precedes the authorized commercial effective date.");
        }

        List<PendingLine> pendingLines = validateWorkLines(actor, entityId, ticketId, authorization, request.lines());
        boolean hasParts = pendingLines.stream().anyMatch(line -> line.consumptionId() != null);
        if (!hasParts && parts.history(actor, entityId, ticketId, 0, 1).total() > 0) {
            throw new IllegalArgumentException("Completed work must account for its ticket-linked issued parts.");
        }

        Instant completedAt = clock.instant();
        LocalDate performedOn = requestedPerformedOn == null
                ? completedAt.atZone(ticket.businessHoursCalendar().zoneId()).toLocalDate() : requestedPerformedOn;
        ticketAsOfOperations.validateAsOfBusinessDate(actor, entityId, ticketId, performedOn);
        long workId = insertWork(actor, entityId, ticketId, request, fingerprint, completedAt, performedOn);
        insertWorkLines(entityId, ticketId, workId, authorization.id(), pendingLines);
        if (hasParts) {
            ticketAsOfOperations.completeWithPartsAsOf(actor, entityId, ticketId, workId, performedOn);
        } else {
            ticketAsOfOperations.transitionAsOf(actor, entityId, ticketId, new ServiceTicketTransitionRequest(
                    completionEventKey(workId), ServiceTicketCommand.COMPLETE_NO_PARTS,
                    "Billable work source " + workId), performedOn);
        }
        platform.recordAuditEvent(actor, "Recorded Service billable work " + workId
                + " for ticket " + ticket.reference());
        return assembleWork(actor, findWorkRow(entityId, workId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ServiceBillableWork billableWork(Actor actor, long entityId, long billableWorkId) {
        requireRead(actor, entityId);
        requirePositive(billableWorkId, "Service billable-work source");
        return assembleWork(actor, findWorkRow(entityId, billableWorkId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceBillableInvoiceLink linkInvoice(Actor actor, long entityId, long billableWorkId,
                                                 long invoiceId, String sourceKey,
                                                 List<ServiceBillableInvoiceLink.Line> lines) {
        Objects.requireNonNull(lines, "lines");
        requireWrite(actor, entityId);
        requirePositive(billableWorkId, "Service billable-work source");
        requirePositive(invoiceId, "Receivables invoice");
        entityWriteLock.lock(entityId);
        ServiceBillableWork work = assembleWork(actor, findWorkRow(entityId, billableWorkId));
        validateSourceKey(work, sourceKey);
        List<ServiceBillableInvoiceLink.Line> orderedLines = lines.stream()
                .map(line -> Objects.requireNonNull(line, "line"))
                .sorted(Comparator.comparingInt(ServiceBillableInvoiceLink.Line::serviceLineNumber)).toList();
        validateInvoiceLines(work, orderedLines);

        InvoiceLinkRow existing = findInvoiceLinkRow(entityId, billableWorkId);
        if (existing != null) {
            ServiceBillableInvoiceLink link = assembleInvoiceLink(existing);
            if (link.outcome() != ServiceBillableInvoiceLink.Outcome.INVOICED
                    || link.invoiceId() != invoiceId || !link.sourceKey().equals(sourceKey)
                    || !link.lines().equals(orderedLines)) {
                throw new IllegalArgumentException("Service work already has a different Receivables link.");
            }
            return link;
        }

        long linkId = insertInvoiceLink(actor, work, sourceKey, ServiceBillableInvoiceLink.Outcome.INVOICED,
                invoiceId);
        insertInvoiceLinkLines(entityId, linkId, invoiceId, orderedLines);
        platform.recordAuditEvent(actor, "Linked Service billable work " + billableWorkId
                + " to Receivables invoice " + invoiceId);
        return assembleInvoiceLink(findInvoiceLinkRow(entityId, billableWorkId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceBillableInvoiceLink recordNoCharge(Actor actor, long entityId, long billableWorkId,
                                                      String sourceKey) {
        requireWrite(actor, entityId);
        requirePositive(billableWorkId, "Service billable-work source");
        entityWriteLock.lock(entityId);
        ServiceBillableWork work = assembleWork(actor, findWorkRow(entityId, billableWorkId));
        validateSourceKey(work, sourceKey);
        if (work.lines().stream().anyMatch(line -> line.extendedAmount().signum() != 0)) {
            throw new IllegalArgumentException("A Service source with a nonzero extension cannot be recorded as no-charge.");
        }

        InvoiceLinkRow existing = findInvoiceLinkRow(entityId, billableWorkId);
        if (existing != null) {
            ServiceBillableInvoiceLink link = assembleInvoiceLink(existing);
            if (link.outcome() != ServiceBillableInvoiceLink.Outcome.NO_CHARGE
                    || !link.sourceKey().equals(sourceKey)) {
                throw new IllegalArgumentException("Service work already has a different billing outcome.");
            }
            return link;
        }

        insertInvoiceLink(actor, work, sourceKey, ServiceBillableInvoiceLink.Outcome.NO_CHARGE, null);
        platform.recordAuditEvent(actor, "Recorded no-charge Service billable work " + billableWorkId);
        return assembleInvoiceLink(findInvoiceLinkRow(entityId, billableWorkId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public Optional<ServiceBillableInvoiceLink> invoiceLink(Actor actor, long entityId, long billableWorkId) {
        requireRead(actor, entityId);
        requirePositive(billableWorkId, "Service billable-work source");
        return Optional.ofNullable(findInvoiceLinkRow(entityId, billableWorkId)).map(this::assembleInvoiceLink);
    }

    private ServiceChargeAuthorization.BillTo billingAddress(Actor actor, long entityId, ServiceTicket ticket,
                                                             ServiceChargeAuthorizationRequest request) {
        CrmAddress address = crm.addresses(actor, entityId, ticket.customerAccountId()).stream()
                .filter(row -> row.id() == request.billingAddressId()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Approved CRM billing address was not found."));
        if (address.entityId() != entityId || address.accountId() != ticket.customerAccountId()
                || address.type() != AddressType.BILLING || address.revision() != request.billingAddressRevision()) {
            throw new IllegalArgumentException("Billing address must be the current approved revision for the ticket customer.");
        }
        return new ServiceChargeAuthorization.BillTo(address.id(), address.revision(), address.line1(),
                address.line2(), address.city(), address.region(), address.postalCode(),
                address.countryCode().toUpperCase(java.util.Locale.ROOT));
    }

    private void validateAuthorizationLines(Actor actor, long entityId,
                                            ServiceChargeAuthorizationRequest request) {
        for (ServiceChargeAuthorizationRequest.Line line : request.lines()) {
            if (line.disposition() == ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE
                    && line.rateEffectiveOn().isAfter(request.effectiveOn())) {
                throw new IllegalArgumentException("Approved rate is not effective on the authorization date.");
            }
            if (line.type() == ServiceChargeAuthorizationRequest.LineType.PART) {
                var sku = catalog.sku(actor, entityId, line.catalogSkuId());
                if (sku.entityId() != entityId || sku.id() != line.catalogSkuId()
                        || !sku.unitCode().equals(line.unitCode())) {
                    throw new IllegalArgumentException("Authorized part rate must use the same-entity Catalog base unit.");
                }
            }
        }
    }

    private List<PendingLine> validateWorkLines(Actor actor, long entityId, long ticketId,
                                                ServiceChargeAuthorization authorization,
                                                List<ServiceBillableWorkRequest.Line> requested) {
        Map<Integer, ServiceChargeAuthorizationRequest.Line> authorized = new HashMap<>();
        authorization.lines().forEach(line -> authorized.put(line.lineNumber(), line));
        Set<Integer> laborLineNumbers = new HashSet<>();
        List<PendingLine> result = new ArrayList<>();
        for (ServiceBillableWorkRequest.Line requestLine : requested) {
            ServiceChargeAuthorizationRequest.Line approved = authorized.get(requestLine.authorizationLineNumber());
            if (approved == null) {
                throw new IllegalArgumentException("Work line does not reference an authorized charge line.");
            }
            boolean partLine = approved.type() == ServiceChargeAuthorizationRequest.LineType.PART;
            if (partLine != (requestLine.servicePartConsumptionId() != null)) {
                throw new IllegalArgumentException("Work line physical-source type does not match its authorization.");
            }
            Long movementId = null;
            Integer movementLineNumber = null;
            if (partLine) {
                ServicePartConsumption consumption = parts.consumption(actor, entityId, ticketId,
                        requestLine.servicePartConsumptionId());
                InventoryMovementLine movementLine = consumption.inventoryMovement().lines().stream()
                        .filter(line -> line.lineNumber() == requestLine.inventoryMovementLineNumber()).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Inventory issue line was not found."));
                if (movementLine.skuId() != approved.catalogSkuId()
                        || !movementLine.unitCode().equals(approved.unitCode())
                        || requestLine.actualQuantity().compareTo(movementLine.quantity()) > 0) {
                    throw new IllegalArgumentException("Actual part quantity must match an issued same-SKU base-unit line.");
                }
                movementId = consumption.inventoryMovementId();
                movementLineNumber = movementLine.lineNumber();
            } else if (!laborLineNumbers.add(approved.lineNumber())) {
                throw new IllegalArgumentException("Each authorized labor line may be completed only once.");
            }
            java.math.BigDecimal amount = approved.disposition()
                    == ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE
                    ? approved.approvedUnitRate().multiply(requestLine.actualQuantity()) : java.math.BigDecimal.ZERO;
            result.add(new PendingLine(requestLine.lineNumber(), approved, requestLine.actualQuantity(), amount,
                    requestLine.servicePartConsumptionId(), movementId, movementLineNumber));
        }
        return List.copyOf(result);
    }

    private long insertAuthorization(Actor actor, long entityId, long ticketId, long customerAccountId,
                                     ServiceChargeAuthorizationRequest request,
                                     ServiceChargeAuthorization.BillTo billTo, String fingerprint,
                                     Instant approvedAt) {
        String sql = "INSERT INTO service_charge_authorization (entity_id, ticket_id, customer_account_id, "
                + "request_key, payload_fingerprint, approval_source_type, approval_source_reference, "
                + "approval_source_revision, effective_on, approval_evidence_reference, billing_address_id, "
                + "billing_address_revision, bill_to_line1, bill_to_line2, bill_to_city, bill_to_region, "
                + "bill_to_postal_code, bill_to_country_code, currency, approved_by, approved_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        long id = insertGenerated(sql, entityId, ticketId, customerAccountId, request.requestKey(), fingerprint,
                request.approvalSourceType(), request.approvalSourceReference(), request.approvalSourceRevision(),
                Date.valueOf(request.effectiveOn()), request.approvalEvidenceReference(), billTo.addressId(),
                billTo.revision(), billTo.line1(), billTo.line2(), billTo.city(), billTo.region(),
                billTo.postalCode(), billTo.countryCode(), request.currency(), actor.id(), approvedAt.toString());
        return id;
    }

    private void insertAuthorizationLines(long entityId, long authorizationId,
                                          List<ServiceChargeAuthorizationRequest.Line> lines) {
        String sql = "INSERT INTO service_charge_authorization_line (entity_id, authorization_id, line_number, "
                + "line_type, description, catalog_sku_id, unit_code, approved_unit_rate, price_basis, "
                + "rate_source_type, rate_source_reference, rate_source_revision, rate_effective_on, "
                + "tax_category, disposition, disposition_evidence_reference) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, "
                + "?, ?, ?, ?, ?, ?, ?)";
        for (ServiceChargeAuthorizationRequest.Line line : lines) {
            jdbc.update(sql, entityId, authorizationId, line.lineNumber(), line.type().name(), line.description(),
                    line.catalogSkuId(), line.unitCode(), line.approvedUnitRate().toPlainString(),
                    name(line.priceBasis()), line.rateSourceType(), line.rateSourceReference(),
                    line.rateSourceRevision(), sqlDate(line.rateEffectiveOn()), line.taxCategory(),
                    line.disposition().name(), line.dispositionEvidenceReference());
        }
    }

    private long insertWork(Actor actor, long entityId, long ticketId, ServiceBillableWorkRequest request,
                            String fingerprint, Instant completedAt, LocalDate performedOn) {
        String sql = "INSERT INTO service_billable_work (entity_id, ticket_id, authorization_id, request_key, "
                + "payload_fingerprint, completion_evidence_reference, invoice_date, recorded_by, completed_at, "
                + "performed_on) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        return insertGenerated(sql, entityId, ticketId, request.authorizationId(), request.requestKey(), fingerprint,
                request.completionEvidenceReference(), Date.valueOf(request.invoiceDate()), actor.id(),
                completedAt.toString(), Date.valueOf(performedOn));
    }

    private void insertWorkLines(long entityId, long ticketId, long workId, long authorizationId,
                                 List<PendingLine> lines) {
        String sql = "INSERT INTO service_billable_work_line (entity_id, ticket_id, billable_work_id, "
                + "authorization_id, line_number, authorization_line_number, actual_quantity, extended_amount, "
                + "service_part_consumption_id, inventory_movement_id, movement_line_number) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        for (PendingLine line : lines) {
            jdbc.update(sql, entityId, ticketId, workId, authorizationId, line.lineNumber(),
                    line.authorizationLine().lineNumber(), line.actualQuantity().toPlainString(),
                    line.extendedAmount().toPlainString(), line.consumptionId(), line.movementId(),
                    line.movementLineNumber());
        }
    }

    private long insertGenerated(String sql, Object... values) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            return statement;
        }, key);
        Object generatedId = key.getKeys().entrySet().stream()
                .filter(entry -> "id".equalsIgnoreCase(entry.getKey()))
                .map(Map.Entry::getValue).findFirst().orElse(null);
        if (!(generatedId instanceof Number number) || number.longValue() < 1) {
            throw new IllegalStateException("Database did not return a Service billing-evidence identifier.");
        }
        return number.longValue();
    }

    private ServiceChargeAuthorization assembleAuthorization(AuthorizationRow row) {
        List<ServiceChargeAuthorizationRequest.Line> lines = jdbc.query("SELECT line_number, line_type, description, "
                        + "catalog_sku_id, unit_code, approved_unit_rate, price_basis, rate_source_type, "
                        + "rate_source_reference, rate_source_revision, rate_effective_on, tax_category, "
                        + "disposition, disposition_evidence_reference FROM service_charge_authorization_line "
                        + "WHERE entity_id = ? AND authorization_id = ? ORDER BY line_number",
                AUTHORIZATION_LINE_ROW, row.entityId(), row.id()).stream().map(AuthorizationLineRow::toLine).toList();
        ServiceChargeAuthorization.BillTo billTo = new ServiceChargeAuthorization.BillTo(row.billingAddressId(),
                row.billingAddressRevision(), row.billToLine1(), row.billToLine2(), row.billToCity(),
                row.billToRegion(), row.billToPostalCode(), row.billToCountryCode());
        return new ServiceChargeAuthorization(row.id(), row.entityId(), row.ticketId(), row.customerAccountId(),
                row.requestKey(), row.approvalSourceType(), row.approvalSourceReference(),
                row.approvalSourceRevision(), row.effectiveOn(), row.approvalEvidenceReference(), billTo,
                row.currency(), row.approvedBy(), row.approvedAt(), lines);
    }

    private ServiceBillableWork assembleWork(Actor actor, WorkRow row) {
        ServiceChargeAuthorization authorization = authorization(actor, row.entityId(), row.authorizationId());
        ServiceTicket ticket = tickets.ticket(actor, row.entityId(), row.ticketId());
        Map<Integer, ServiceChargeAuthorizationRequest.Line> approved = new HashMap<>();
        authorization.lines().forEach(line -> approved.put(line.lineNumber(), line));
        List<ServiceBillableWork.Line> lines = jdbc.query("SELECT line_number, authorization_line_number, "
                        + "actual_quantity, extended_amount, service_part_consumption_id, inventory_movement_id, "
                        + "movement_line_number FROM service_billable_work_line WHERE entity_id = ? "
                        + "AND billable_work_id = ? ORDER BY line_number",
                WORK_LINE_ROW, row.entityId(), row.id()).stream().map(line -> {
            ServiceChargeAuthorizationRequest.Line approvedLine = approved.get(line.authorizationLineNumber());
            if (approvedLine == null) {
                throw new IllegalStateException("Persisted Service work references a missing authorization line.");
            }
            return new ServiceBillableWork.Line(line.lineNumber(), line.authorizationLineNumber(),
                    line.actualQuantity(), line.extendedAmount(), approvedLine.unitCode(), line.consumptionId(),
                    line.movementId(), line.movementLineNumber(), approvedLine.catalogSkuId());
        }).toList();
        return new ServiceBillableWork(row.id(), row.entityId(), row.ticketId(), row.requestKey(),
                row.completionEvidenceReference(), row.invoiceDate(), row.recordedBy(), row.completedAt(), ticket,
                authorization, lines, row.performedOn());
    }

    private AuthorizationRow findAuthorizationRow(long entityId, long authorizationId) {
        return jdbc.query("SELECT entity_id, id, ticket_id, customer_account_id, request_key, payload_fingerprint, "
                        + "approval_source_type, approval_source_reference, approval_source_revision, effective_on, "
                        + "approval_evidence_reference, billing_address_id, billing_address_revision, "
                        + "bill_to_line1, bill_to_line2, bill_to_city, bill_to_region, bill_to_postal_code, "
                        + "bill_to_country_code, currency, approved_by, approved_at "
                        + "FROM service_charge_authorization WHERE entity_id = ? AND id = ?",
                AUTHORIZATION_ROW, entityId, authorizationId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Service charge authorization not found."));
    }

    private WorkRow findWorkRow(long entityId, long workId) {
        return jdbc.query("SELECT entity_id, id, ticket_id, authorization_id, request_key, payload_fingerprint, "
                        + "completion_evidence_reference, invoice_date, recorded_by, completed_at, performed_on "
                        + "FROM service_billable_work WHERE entity_id = ? AND id = ?",
                WORK_ROW, entityId, workId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Service billable-work source not found."));
    }

    private void validateSourceKey(ServiceBillableWork work, String sourceKey) {
        if (sourceKey == null || !work.sourceKey().equals(sourceKey)) {
            throw new IllegalArgumentException("Service billing source key does not match the immutable work source.");
        }
    }

    private void validateInvoiceLines(ServiceBillableWork work, List<ServiceBillableInvoiceLink.Line> lines) {
        Map<Integer, ServiceChargeAuthorizationRequest.Line> authorizationLines = new HashMap<>();
        work.authorization().lines().forEach(line -> authorizationLines.put(line.lineNumber(), line));
        Set<Integer> expectedServiceLines = new HashSet<>();
        for (ServiceBillableWork.Line line : work.lines()) {
            ServiceChargeAuthorizationRequest.Line authorizationLine =
                    authorizationLines.get(line.authorizationLineNumber());
            if (authorizationLine == null) {
                throw new IllegalStateException("Service work references a missing authorization line.");
            }
            if (authorizationLine.disposition() == ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE) {
                expectedServiceLines.add(line.lineNumber());
            }
        }
        if (expectedServiceLines.isEmpty()
                || work.lines().stream().noneMatch(line -> line.extendedAmount().signum() > 0)
                || lines.size() != expectedServiceLines.size()
                || lines.stream().anyMatch(line -> !expectedServiceLines.remove(line.serviceLineNumber()))
                || !expectedServiceLines.isEmpty()) {
            throw new IllegalArgumentException("Service invoice lines must match every charged work line exactly once.");
        }
    }

    private long insertInvoiceLink(Actor actor, ServiceBillableWork work, String sourceKey,
                                   ServiceBillableInvoiceLink.Outcome outcome, Long invoiceId) {
        return insertGenerated("INSERT INTO service_billable_invoice_link (entity_id, billable_work_id, "
                        + "source_key, outcome, receivable_invoice_id, currency, invoice_date, linked_by, linked_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                work.entityId(), work.id(), sourceKey, outcome.name(), invoiceId, work.authorization().currency(),
                Date.valueOf(work.invoiceDate()), actor.id(), Timestamp.from(clock.instant()));
    }

    private void insertInvoiceLinkLines(long entityId, long linkId, long invoiceId,
                                        List<ServiceBillableInvoiceLink.Line> lines) {
        for (ServiceBillableInvoiceLink.Line line : lines) {
            jdbc.update("INSERT INTO service_billable_invoice_line_link (entity_id, link_id, "
                            + "receivable_invoice_id, service_line_number, receivable_line_number, tax_rule_id) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, linkId, invoiceId, line.serviceLineNumber(), line.receivableInvoiceLineNumber(),
                    line.taxRuleId());
        }
    }

    private InvoiceLinkRow findInvoiceLinkRow(long entityId, long billableWorkId) {
        return jdbc.query("SELECT entity_id, id, billable_work_id, source_key, outcome, receivable_invoice_id, "
                        + "currency, invoice_date, linked_by, linked_at FROM service_billable_invoice_link "
                        + "WHERE entity_id = ? AND billable_work_id = ?",
                INVOICE_LINK_ROW, entityId, billableWorkId).stream().findFirst().orElse(null);
    }

    private ServiceBillableInvoiceLink assembleInvoiceLink(InvoiceLinkRow row) {
        List<ServiceBillableInvoiceLink.Line> lines = jdbc.query("SELECT service_line_number, "
                        + "receivable_line_number, tax_rule_id FROM service_billable_invoice_line_link "
                        + "WHERE entity_id = ? AND link_id = ? ORDER BY service_line_number",
                INVOICE_LINK_LINE_ROW, row.entityId(), row.id());
        return new ServiceBillableInvoiceLink(row.entityId(), row.billableWorkId(), row.sourceKey(),
                row.outcome(), row.invoiceId(), row.currency(), row.invoiceDate(), row.linkedAt(), row.linkedBy(),
                lines);
    }

    private Long findId(String sql, Object... args) {
        return jdbc.query(sql, (rs, row) -> rs.getLong("id"), args).stream().findFirst().orElse(null);
    }

    private static String authorizationFingerprint(long entityId, long ticketId,
                                                   ServiceChargeAuthorizationRequest request) {
        MessageDigest digest = digest();
        updateLong(digest, entityId);
        updateLong(digest, ticketId);
        updateField(digest, request.requestKey());
        updateField(digest, request.approvalSourceType());
        updateField(digest, request.approvalSourceReference());
        updateField(digest, request.approvalSourceRevision());
        updateField(digest, request.effectiveOn().toString());
        updateField(digest, request.approvalEvidenceReference());
        updateLong(digest, request.billingAddressId());
        updateLong(digest, request.billingAddressRevision());
        updateField(digest, request.currency());
        updateLong(digest, request.lines().size());
        for (ServiceChargeAuthorizationRequest.Line line : request.lines()) {
            updateLong(digest, line.lineNumber());
            updateField(digest, line.type().name());
            updateField(digest, line.description());
            updateNullableField(digest, line.catalogSkuId() == null ? null : line.catalogSkuId().toString());
            updateField(digest, line.unitCode());
            updateField(digest, decimal(line.approvedUnitRate()));
            updateNullableField(digest, name(line.priceBasis()));
            updateNullableField(digest, line.rateSourceType());
            updateNullableField(digest, line.rateSourceReference());
            updateNullableField(digest, line.rateSourceRevision());
            updateNullableField(digest, line.rateEffectiveOn() == null ? null : line.rateEffectiveOn().toString());
            updateNullableField(digest, line.taxCategory());
            updateField(digest, line.disposition().name());
            updateNullableField(digest, line.dispositionEvidenceReference());
        }
        return java.util.HexFormat.of().formatHex(digest.digest());
    }

    private static String workFingerprint(long entityId, long ticketId, ServiceBillableWorkRequest request) {
        return workFingerprint(entityId, ticketId, request, null);
    }

    private static String workFingerprint(long entityId, long ticketId, ServiceBillableWorkRequest request,
                                         LocalDate performedOn) {
        MessageDigest digest = digest();
        updateLong(digest, entityId);
        updateLong(digest, ticketId);
        updateField(digest, request.requestKey());
        updateLong(digest, request.authorizationId());
        updateField(digest, request.completionEvidenceReference());
        updateField(digest, request.invoiceDate().toString());
        updateLong(digest, request.lines().size());
        for (ServiceBillableWorkRequest.Line line : request.lines()) {
            updateLong(digest, line.lineNumber());
            updateLong(digest, line.authorizationLineNumber());
            updateField(digest, decimal(line.actualQuantity()));
            updateNullableField(digest, line.servicePartConsumptionId() == null
                    ? null : line.servicePartConsumptionId().toString());
            updateNullableField(digest, line.inventoryMovementLineNumber() == null
                    ? null : line.inventoryMovementLineNumber().toString());
        }
        if (performedOn != null) {
            updateField(digest, "SERVICE-BILLABLE-WORK-PERFORMED-ON-V1");
            updateField(digest, performedOn.toString());
        }
        return java.util.HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable for Service billing evidence.", exception);
        }
    }

    private static void updateNullableField(MessageDigest digest, String value) {
        updateField(digest, value == null ? "N" : "V" + value);
    }

    private static void updateLong(MessageDigest digest, long value) {
        digest.update(ByteBuffer.allocate(Long.BYTES).putLong(value).array());
    }

    private static void updateField(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private static String decimal(java.math.BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static Date sqlDate(LocalDate date) {
        return date == null ? null : Date.valueOf(date);
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static Integer nullableInteger(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static String nullableString(ResultSet rs, String column) throws SQLException {
        String value = rs.getString(column);
        return rs.wasNull() ? null : value;
    }

    private static LocalDate nullableDate(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static String completionEventKey(long workId) {
        return "BILLABLE-WORK/" + workId;
    }

    private void requireRead(Actor actor, long entityId) {
        if (entityId < 1) {
            throw new IllegalArgumentException("A positive legal entity identifier is required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void requireWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may record Service billing evidence.");
        }
        requireRead(actor, entityId);
    }

    private static void requirePositive(long id, String label) {
        if (id < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private record AuthorizationRow(long entityId, long id, long ticketId, long customerAccountId,
                                    String requestKey, String payloadFingerprint, String approvalSourceType,
                                    String approvalSourceReference, String approvalSourceRevision,
                                    LocalDate effectiveOn, String approvalEvidenceReference,
                                    long billingAddressId, int billingAddressRevision, String billToLine1,
                                    String billToLine2, String billToCity, String billToRegion,
                                    String billToPostalCode, String billToCountryCode, String currency,
                                    String approvedBy, Instant approvedAt) {}

    private record AuthorizationLineRow(int lineNumber, ServiceChargeAuthorizationRequest.LineType type,
                                        String description, Long catalogSkuId, String unitCode,
                                        java.math.BigDecimal approvedUnitRate, String priceBasis,
                                        String rateSourceType, String rateSourceReference,
                                        String rateSourceRevision, LocalDate rateEffectiveOn,
                                        String taxCategory, ServiceChargeAuthorizationRequest.Disposition disposition,
                                        String dispositionEvidenceReference) {
        private ServiceChargeAuthorizationRequest.Line toLine() {
            return new ServiceChargeAuthorizationRequest.Line(lineNumber, type, description, catalogSkuId,
                    unitCode, approvedUnitRate, priceBasis == null ? null
                    : ServiceChargeAuthorizationRequest.PriceBasis.valueOf(priceBasis), rateSourceType,
                    rateSourceReference, rateSourceRevision, rateEffectiveOn, taxCategory, disposition,
                    dispositionEvidenceReference);
        }
    }

    private record WorkRow(long entityId, long id, long ticketId, long authorizationId, String requestKey,
                           String payloadFingerprint, String completionEvidenceReference, LocalDate invoiceDate,
                           String recordedBy, Instant completedAt, Optional<LocalDate> performedOn) {}

    private record WorkLineRow(int lineNumber, int authorizationLineNumber, java.math.BigDecimal actualQuantity,
                               java.math.BigDecimal extendedAmount, Long consumptionId, Long movementId,
                               Integer movementLineNumber) {}

    private record PendingLine(int lineNumber, ServiceChargeAuthorizationRequest.Line authorizationLine,
                               java.math.BigDecimal actualQuantity, java.math.BigDecimal extendedAmount,
                               Long consumptionId, Long movementId, Integer movementLineNumber) {}

    private record InvoiceLinkRow(long entityId, long billableWorkId, long id, String sourceKey,
                                  ServiceBillableInvoiceLink.Outcome outcome, Long invoiceId, String currency,
                                  LocalDate invoiceDate, String linkedBy, Instant linkedAt) {}
}