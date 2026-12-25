// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionKind;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionOutcome;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.WipMaterialReturnRequest;
import org.kitchensink.erp.workflow.api.WipMaterialReturnResult;
import org.kitchensink.erp.workflow.api.WipMaterialReturnWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates the immutable return authorization, physical WIP disposition, Accounting posting, and audit. */
public final class WipMaterialReturnWorkflowServiceImpl implements WipMaterialReturnWorkflowService {
    private static final Pattern REFERENCE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,19}");
    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final WorkOrderService workOrders;
    private final InventoryService inventory;
    private final JdbcInventoryWipSourceVerifier wipSources;
    private final JdbcProductionWipAccountingPostingService postings;

    /** Creates the public-contract-only WIP material-return coordinator.
     * @param jdbc transaction-aware access to Workflow-owned return events and entity locks
     * @param platform entity authorization, fiscal-period checks, and audit trail
     * @param workOrders owner of the source work-order lifecycle state
     * @param inventory owner of physical WIP return movements and source-cost evidence
     * @param wipSources Workflow event store and Inventory authorization port
     * @param postings Workflow owner of the atomic WIP Accounting posting
     */
    public WipMaterialReturnWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform,
                                                 WorkOrderService workOrders, InventoryService inventory,
                                                 JdbcInventoryWipSourceVerifier wipSources,
                                                 JdbcProductionWipAccountingPostingService postings) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.workOrders = Objects.requireNonNull(workOrders);
        this.inventory = Objects.requireNonNull(inventory);
        this.wipSources = Objects.requireNonNull(wipSources);
        this.postings = Objects.requireNonNull(postings);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public WipMaterialReturnResult returnWipMaterial(Actor actor, long entityId,
                                                      WipMaterialReturnRequest request) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        CanonicalRequest canonical = canonicalize(entityId, Objects.requireNonNull(request, "request"));
        platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        JdbcInventoryWipSourceVerifier.WipMaterialReturnEvent existing =
                wipSources.wipMaterialReturnEvent(entityId, canonical.request().returnReference());
        if (existing != null) {
            if (!existing.matches(existing.sourceWorkflowEventId(), canonical.request(),
                    canonical.request().baseQuantity(), canonical.requestHash())) {
                throw new IllegalArgumentException("WIP material return reference already belongs to another request.");
            }
            return persistedResult(actor, existing);
        }

        long workOrderId = wipSources.sourceWorkOrderId(entityId, canonical.request().issueMovementId(),
                canonical.request().issueLineNumber());
        WorkOrder workOrder = workOrders.workOrder(actor, entityId, workOrderId);
        if (workOrder.id() != workOrderId || workOrder.entityId() != entityId
                || workOrder.state() != WorkOrderState.IN_PROGRESS) {
            throw new IllegalStateException("New WIP returns require an in-progress work order.");
        }

        JdbcInventoryWipSourceVerifier.WipMaterialReturnEvent event = wipSources.recordWipMaterialReturnEvent(
                actor, entityId, canonical.request(), canonical.requestHash());
        InventoryWipDispositionEvent disposition = inventory.receiveWipLinkedReturn(actor, entityId,
                canonical.request().returnReference(), event.workflowEventId(), canonical.request().issueMovementId(),
                canonical.request().issueLineNumber(), canonical.request().destinationBinId(),
                canonical.request().baseQuantity(), canonical.request().returnDate(), canonical.request().restockable(),
                canonical.request().reason(), canonical.requestHash());
        verifyDisposition(event, disposition);
        Long journalId = postings.postMaterialReturn(actor, event, disposition);
        WipMaterialReturnResult result = result(event, disposition, journalId);
        platform.recordAuditEvent(actor, "Workflow returned WIP material "
                + canonical.request().returnReference() + " from Inventory issue "
                + canonical.request().issueMovementId() + " line " + canonical.request().issueLineNumber() + ".");
        return result;
    }

    private WipMaterialReturnResult persistedResult(Actor actor,
            JdbcInventoryWipSourceVerifier.WipMaterialReturnEvent event) {
        WipMaterialReturnRequest request = event.request();
        InventoryWipDispositionEvent disposition = inventory.receiveWipLinkedReturn(actor, event.entityId(),
                request.returnReference(), event.workflowEventId(), request.issueMovementId(),
                request.issueLineNumber(), request.destinationBinId(), request.baseQuantity(), request.returnDate(),
                request.restockable(), request.reason(), event.requestHash());
        verifyDisposition(event, disposition);
        Long journalId = postings.postMaterialReturn(actor, event, disposition);
        return result(event, disposition, journalId);
    }

    private static WipMaterialReturnResult result(
            JdbcInventoryWipSourceVerifier.WipMaterialReturnEvent event,
            InventoryWipDispositionEvent disposition, Long journalId) {
        return new WipMaterialReturnResult(event.entityId(), event.workflowEventId(), event.eventKind(),
                event.sourceWorkflowEventId(), event.workOrderId(), event.productionRunId(),
                event.materialLineNumber(), event.request(),
                disposition, journalId, event.recordedAt());
    }

    private static void verifyDisposition(JdbcInventoryWipSourceVerifier.WipMaterialReturnEvent event,
                                          InventoryWipDispositionEvent disposition) {
        Objects.requireNonNull(disposition, "Inventory WIP material return disposition");
        WipMaterialReturnRequest request = event.request();
        InventoryWipDispositionOutcome expectedOutcome = request.restockable()
                ? InventoryWipDispositionOutcome.RESTOCKED : InventoryWipDispositionOutcome.SCRAPPED;
        if (disposition.entityId() != event.entityId() || disposition.workflowEventId() != event.workflowEventId()
                || disposition.issueMovementId() != request.issueMovementId()
                || disposition.issueLineNumber() != request.issueLineNumber()
                || disposition.kind() != InventoryWipDispositionKind.RETURN
                || disposition.outcome() != expectedOutcome
                || disposition.movementId() == null || disposition.movementId() < 1
                || disposition.quantity().compareTo(request.baseQuantity()) != 0
                || !disposition.requestHash().equals(event.requestHash())) {
            throw new IllegalStateException("Inventory returned a WIP material disposition inconsistent with Workflow.");
        }
    }

    private static CanonicalRequest canonicalize(long entityId, WipMaterialReturnRequest request) {
        String reference = request.returnReference() == null
                ? "" : request.returnReference().strip().toUpperCase(Locale.ROOT);
        if (!REFERENCE.matcher(reference).matches()) {
            throw new IllegalArgumentException("Return reference must be 1-20 canonical ASCII letters, digits, '_' or '-'.");
        }
        String reason = request.reason() == null ? "" : request.reason().strip();
        if (reason.isEmpty() || reason.length() > 240) {
            throw new IllegalArgumentException("Return reason must contain 1-240 characters after trimming.");
        }
        if (request.issueMovementId() < 1 || request.issueLineNumber() < 1 || request.destinationBinId() < 1) {
            throw new IllegalArgumentException("WIP material return source and destination identifiers must be positive.");
        }
        BigDecimal quantity = request.baseQuantity();
        if (quantity == null || quantity.signum() <= 0 || quantity.scale() > 6) {
            throw new IllegalArgumentException("WIP material return quantity must be positive with at most six decimals.");
        }
        BigDecimal persistedQuantity = quantity.setScale(6, java.math.RoundingMode.UNNECESSARY);
        if (persistedQuantity.precision() > 19) {
            throw new IllegalArgumentException("WIP material return quantity exceeds Inventory source limits.");
        }
        LocalDate returnDate = Objects.requireNonNull(request.returnDate(), "returnDate");
        WipMaterialReturnRequest canonicalRequest = new WipMaterialReturnRequest(reference,
                request.issueMovementId(), request.issueLineNumber(), persistedQuantity, request.destinationBinId(),
                returnDate, request.restockable(), reason);
        return new CanonicalRequest(canonicalRequest, requestHash(entityId, canonicalRequest));
    }

    /** Computes the proposal's fixed-order SHA-256 digest over canonical UTF-8 request fields. */
    private static String requestHash(long entityId, WipMaterialReturnRequest request) {
        String preimage = "schemaVersion=1\n"
                + "eventKind=WIP_MATERIAL_RETURN\n"
                + "entityId=" + entityId + "\n"
                + "returnReferenceUtf8Hex=" + utf8Hex(request.returnReference()) + "\n"
                + "issueMovementId=" + request.issueMovementId() + "\n"
                + "issueLineNumber=" + request.issueLineNumber() + "\n"
                + "destinationBinId=" + request.destinationBinId() + "\n"
                + "baseQuantity=" + request.baseQuantity().stripTrailingZeros().toPlainString() + "\n"
                + "returnDate=" + request.returnDate() + "\n"
                + "restockable=" + request.restockable() + "\n"
                + "reasonUtf8Hex=" + utf8Hex(request.reason()) + "\n";
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(preimage.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for WIP material return identity.", exception);
        }
    }

    private static String utf8Hex(String value) {
        return HexFormat.of().formatHex(value.getBytes(StandardCharsets.UTF_8));
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private static void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators can return WIP material.");
        }
    }

    private static void requirePositive(long value, String label) {
        if (value < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private record CanonicalRequest(WipMaterialReturnRequest request, String requestHash) {}
}