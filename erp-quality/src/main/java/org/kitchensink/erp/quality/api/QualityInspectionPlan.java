// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** Persisted Quality sampling plan linked to an immutable posted Inventory receipt/line snapshot.
 *
 * @param id stable inspection plan identifier
 * @param entityId owning legal entity
 * @param requestKey canonical plan retry key
 * @param reference entity-unique inspection plan reference
 * @param sourceLine minimal immutable receipt-line evidence obtained from Inventory
 * @param lotUnitCount exact discrete base-unit quantity eligible for sampling
 * @param policy sample size and cumulative acceptance/rejection criteria
 * @param planEvidenceReference operator-supplied criteria evidence
 * @param note plan explanation
 * @param status current finding-only state; never an Inventory release or hold
 * @param inspectedUnits latest cumulative inspected count
 * @param observedDefects latest cumulative defect count
 * @param createdBy local administrator who opened the plan
 * @param createdAt plan creation instant
 * @param updatedAt latest result instant, or creation instant without results
 * @param results append-only cumulative result events
 */
public record QualityInspectionPlan(long id, long entityId, String requestKey, String reference,
                                    QualityReceiptLineSnapshot sourceLine, long lotUnitCount,
                                    InspectionSamplingPolicy policy, String planEvidenceReference, String note,
                                    QualityInspectionPlanStatus status, int inspectedUnits, int observedDefects,
                                    String createdBy, Instant createdAt, Instant updatedAt,
                                    List<QualityInspectionResult> results) {
    /** Validates source linkage, terminal status and ordered immutable results.
     *
     * @param id stable inspection plan identifier
     * @param entityId owning legal entity
     * @param requestKey canonical plan retry key
     * @param reference entity-unique inspection plan reference
     * @param sourceLine minimal immutable receipt-line evidence obtained from Inventory
     * @param lotUnitCount exact discrete base-unit quantity eligible for sampling
     * @param policy sample size and cumulative acceptance/rejection criteria
     * @param planEvidenceReference operator-supplied criteria evidence
     * @param note plan explanation
     * @param status current finding-only state
     * @param inspectedUnits latest cumulative inspected count
     * @param observedDefects latest cumulative defect count
     * @param createdBy local administrator who opened the plan
     * @param createdAt plan creation instant
     * @param updatedAt latest result instant, or creation instant without results
     * @param results append-only cumulative result events
     * @throws NullPointerException if a required snapshot or value is {@code null}
     * @throws IllegalArgumentException if source, result history or cumulative status is inconsistent
     */
    public QualityInspectionPlan {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(sourceLine, "sourceLine");
        Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(planEvidenceReference, "planEvidenceReference");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdBy, "createdBy");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        Objects.requireNonNull(results, "results");
        results = List.copyOf(results);
        QualityInspectionPlanStatus expectedStatus = QualityInspectionPlanStatus.OPEN;
        int expectedInspected = 0;
        int expectedDefects = 0;
        boolean invalidResults = false;
        for (int index = 0; index < results.size(); index++) {
            QualityInspectionResult result = results.get(index);
            if (result.entityId() != entityId || result.planId() != id || result.resultNumber() != index + 1
                    || result.fromStatus() != expectedStatus
                    || expectedStatus == QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE
                    || expectedStatus == QualityInspectionPlanStatus.SAMPLE_REJECTED
                    || result.finding().lotUnitCount() != lotUnitCount
                    || result.finding().inspectedUnits() <= expectedInspected
                    || result.finding().observedDefects() < expectedDefects
                    || !result.finding().sourceLotReference().equals(sampleSourceReference(sourceLine))) {
                invalidResults = true;
                break;
            }
            InspectionFinding finding = new InspectionSamplingCalculator().evaluate(new InspectionSampleRequest(
                    entityId, sampleSourceReference(sourceLine), lotUnitCount,
                    result.finding().inspectedUnits(), result.finding().observedDefects(), policy));
            if (!finding.equals(result.finding())) {
                invalidResults = true;
                break;
            }
            expectedInspected = result.finding().inspectedUnits();
            expectedDefects = result.finding().observedDefects();
            expectedStatus = QualityInspectionPlanStatus.valueOf(result.finding().status().name());
        }
        if (id < 1 || entityId < 1 || requestKey.isBlank() || reference.isBlank()
                || !reference.equals("QINSP-" + requestKey.toUpperCase(java.util.Locale.ROOT))
                || sourceLine.entityId() != entityId || lotUnitCount < 1
                || wholeUnits(sourceLine.baseQuantity()) != lotUnitCount
                || planEvidenceReference.isBlank() || note.isBlank() || createdBy.isBlank()
                || inspectedUnits != expectedInspected
                || observedDefects != expectedDefects || status != expectedStatus || invalidResults) {
            throw new IllegalArgumentException("Quality inspection plan source, status or history is inconsistent.");
        }
    }

    /** Returns the stable Quality reference used by the pure sample calculator.
     *
     * @return receipt reference and line number used as the calculator source
     */
    public String sampleSourceReference() {
        return sampleSourceReference(sourceLine);
    }

    private static String sampleSourceReference(QualityReceiptLineSnapshot sourceLine) {
        return sourceLine.receiptReference() + "/LINE-" + sourceLine.lineNumber();
    }

    private static long wholeUnits(BigDecimal quantity) {
        try {
            return quantity.toBigIntegerExact().longValueExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Inspection source quantity is not whole base units.", exception);
        }
    }
}