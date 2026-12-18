// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/**
 * One required skill supplied by the coordinating caller from its own immutable snapshot.
 * @param skillReference stable skill code compared exactly with employee assessments
 * @param minimumLevel minimum illustrative proficiency required; not a credential level
 */
public record WorkforceServiceAppointmentSkillRequirement(String skillReference, WorkforceSkillLevel minimumLevel) {
}
