// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable completed-work source for a future Workflow-to-Receivables handoff; it creates no invoice. */
public record ServiceBillableWork(long id, long entityId, long ticketId, String requestKey,
                                 String completionEvidenceReference, LocalDate invoiceDate,
                                 String recordedBy, Instant completedAt, ServiceTicket ticket,
                                 ServiceChargeAuthorization authorization, List<Line> lines) {
    /** Charge disposition of the complete work source. */
    public enum Outcome { CHARGEABLE, MIXED, NO_CHARGE }

    /** Actual line quantity, exact approved extension and its physical-source lineage where applicable. */
    public record Line(int lineNumber, int authorizationLineNumber, BigDecimal actualQuantity,
                       BigDecimal extendedAmount, String unitCode, Long servicePartConsumptionId,
                       Long inventoryMovementId, Integer inventoryMovementLineNumber, Long catalogSkuId) {
        /** Checks immutable line identity and keeps physical lineage all-or-nothing. */
        public Line {
            Objects.requireNonNull(actualQuantity, "actualQuantity");
            Objects.requireNonNull(extendedAmount, "extendedAmount");
            Objects.requireNonNull(unitCode, "unitCode");
            boolean part = servicePartConsumptionId != null;
            if (lineNumber < 1 || authorizationLineNumber < 1 || actualQuantity.signum() <= 0
                    || extendedAmount.signum() < 0 || unitCode.isBlank()
                    || part != (inventoryMovementId != null) || part != (inventoryMovementLineNumber != null)
                    || part != (catalogSkuId != null) || (part && (servicePartConsumptionId < 1
                    || inventoryMovementId < 1 || inventoryMovementLineNumber < 1 || catalogSkuId < 1))) {
                throw new IllegalArgumentException("Service billable-work line is incomplete.");
            }
        }
    }

    /** Copies source lines and verifies the returned Service snapshots agree. */
    public ServiceBillableWork {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(completionEvidenceReference, "completionEvidenceReference");
        Objects.requireNonNull(invoiceDate, "invoiceDate");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(completedAt, "completedAt");
        Objects.requireNonNull(ticket, "ticket");
        Objects.requireNonNull(authorization, "authorization");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines);
        if (id < 1 || entityId < 1 || ticketId < 1 || lines.isEmpty() || ticket.id() != ticketId
                || ticket.entityId() != entityId || authorization.ticketId() != ticketId
                || authorization.entityId() != entityId || recordedBy.isBlank()) {
            throw new IllegalArgumentException("Service billable-work source is incomplete or inconsistent.");
        }
    }

    /** Returns the stable Receivables source-key convention without creating an invoice. */
    public String sourceKey() {
        return "SERVICE:" + id;
    }

    /** Derives the outcome from immutable authorized dispositions. */
    public Outcome outcome() {
        java.util.Map<Integer, ServiceChargeAuthorizationRequest.Disposition> dispositions = new java.util.HashMap<>();
        authorization.lines().forEach(line -> dispositions.put(line.lineNumber(), line.disposition()));
        boolean chargeable = lines.stream().anyMatch(line -> dispositions.get(line.authorizationLineNumber())
                == ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE);
        boolean covered = lines.stream().anyMatch(line -> dispositions.get(line.authorizationLineNumber())
                != ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE);
        return chargeable ? (covered ? Outcome.MIXED : Outcome.CHARGEABLE) : Outcome.NO_CHARGE;
    }
}