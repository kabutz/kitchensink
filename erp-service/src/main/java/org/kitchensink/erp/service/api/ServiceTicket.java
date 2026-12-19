// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Persisted Service ticket with immutable asset, customer, warranty and SLA snapshots.
 *
 * @param id stable ticket identifier
 * @param entityId owning legal entity
 * @param reference generated human-readable ticket reference
 * @param assetId registered Service asset
 * @param customerAccountId derived CRM customer identifier
 * @param customerReference customer reference snapshot
 * @param customerName customer display-name snapshot
 * @param skuId derived Catalog product identifier
 * @param skuCode Catalog SKU code snapshot
 * @param skuName Catalog SKU name snapshot
 * @param serialCode installed serial snapshot
 * @param sourceSalesOrderId source Sales order identifier
 * @param sourceSalesOrderReference source Sales order reference
 * @param sourceShipmentId source Fulfillment shipment identifier
 * @param sourceShipmentReference source Fulfillment shipment reference
 * @param issueCode normalized issue category
 * @param description operator-reported issue description
 * @param openedAt opening instant in UTC
 * @param openedOn calendar date used for warranty eligibility
 * @param state current persisted ticket state
 * @param warrantyCoverage eligibility snapshot at opening
 * @param warrantyEvidenceReference source warranty document reference
 * @param slaPolicy evidenced target snapshot
 * @param businessHoursCalendar evidenced calendar snapshot
 * @param slaEvidenceReference source agreement reference
 * @param history append-only state and work-note events
 * @param skillSnapshot immutable classification and skill requirements at opening
 */
public record ServiceTicket(long id, long entityId, String reference, long assetId,
                            long customerAccountId, String customerReference, String customerName,
                            long skuId, String skuCode, String skuName, String serialCode,
                            long sourceSalesOrderId, String sourceSalesOrderReference,
                            long sourceShipmentId, String sourceShipmentReference,
                            String issueCode, String description, Instant openedAt, LocalDate openedOn,
                            ServiceTicketState state, WarrantyCoverageResult warrantyCoverage,
                            String warrantyEvidenceReference, ServiceSlaPolicy slaPolicy,
                            BusinessHoursCalendar businessHoursCalendar,
                            String slaEvidenceReference, List<ServiceTicketHistoryEntry> history,
                            ServiceTicketSkillSnapshot skillSnapshot) {
    /** Copies history and validates all required source and policy snapshots. */
    public ServiceTicket {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(customerReference, "customerReference");
        Objects.requireNonNull(customerName, "customerName");
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(skuName, "skuName");
        Objects.requireNonNull(serialCode, "serialCode");
        Objects.requireNonNull(sourceSalesOrderReference, "sourceSalesOrderReference");
        Objects.requireNonNull(sourceShipmentReference, "sourceShipmentReference");
        Objects.requireNonNull(issueCode, "issueCode");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(openedAt, "openedAt");
        Objects.requireNonNull(openedOn, "openedOn");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(warrantyCoverage, "warrantyCoverage");
        Objects.requireNonNull(warrantyEvidenceReference, "warrantyEvidenceReference");
        Objects.requireNonNull(slaPolicy, "slaPolicy");
        Objects.requireNonNull(businessHoursCalendar, "businessHoursCalendar");
        Objects.requireNonNull(slaEvidenceReference, "slaEvidenceReference");
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(skillSnapshot, "skillSnapshot");
        history = List.copyOf(history);
        if (id < 1 || entityId < 1 || assetId < 1 || customerAccountId < 1 || skuId < 1
                || sourceSalesOrderId < 1 || sourceShipmentId < 1 || reference.isBlank()
                || customerReference.isBlank() || customerName.isBlank() || skuCode.isBlank() || skuName.isBlank()
                || serialCode.isBlank() || sourceSalesOrderReference.isBlank() || sourceShipmentReference.isBlank()
                || issueCode.isBlank() || description.isBlank() || warrantyEvidenceReference.isBlank()
                || slaEvidenceReference.isBlank() || history.isEmpty()
                || warrantyCoverage.sourceSalesOrderId() != sourceSalesOrderId
                || warrantyCoverage.sourceShipmentId() != sourceShipmentId
                || !warrantyCoverage.serialCode().equals(serialCode)
                || !warrantyCoverage.issueCode().equals(issueCode)
                || !warrantyCoverage.ticketOpenedOn().equals(openedOn)) {
            throw new IllegalArgumentException("Service ticket snapshots are incomplete or inconsistent");
        }
    }
}