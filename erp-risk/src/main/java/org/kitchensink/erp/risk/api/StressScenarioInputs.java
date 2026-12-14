// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

/**
 * Immutable input availability captured when a stress scenario was computed.
 * Null flags and notes identify legacy snapshots with unknown input availability.
 *
 * @param scenarioId persisted snapshot identifier
 * @param baseMissingInput whether the base assessment lacked any inputs; null if unknown
 * @param baseMissingInputNote stable reason codes captured for the base assessment
 * @param stressedMissingInput whether the stressed assessment lacked inputs; null if unknown
 * @param stressedMissingInputNote stable reason codes captured for the stressed assessment
 */
public record StressScenarioInputs(long scenarioId, Boolean baseMissingInput,
                                  String baseMissingInputNote, Boolean stressedMissingInput,
                                  String stressedMissingInputNote) {}
