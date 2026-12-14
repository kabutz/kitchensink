// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable, fictional skill assessment snapshot for one employee; this record is not verified qualification evidence.
 * @param id stable Workforce-owned assessment ID
 * @param entityId owning legal entity
 * @param employeeId assessed employee in that entity
 * @param skillReference stable entity-independent skill code
 * @param skillName fictional user-entered skill label
 * @param proficiencyLevel illustrative level, not a credential
 * @param assessedOn date of assessment
 * @param validUntil optional inclusive date through which the assessment is recorded as valid
 * @param idempotencyKey entity-scoped request replay key
 * @param assessedBy administrator who recorded the assessment
 * @param recordedAt timestamp when the record was persisted
 */
public record WorkforceSkillAssessment(long id, long entityId, long employeeId, String skillReference,
                                        String skillName, WorkforceSkillLevel proficiencyLevel,
                                        LocalDate assessedOn, LocalDate validUntil,
                                        String idempotencyKey, String assessedBy, Instant recordedAt) {
}
