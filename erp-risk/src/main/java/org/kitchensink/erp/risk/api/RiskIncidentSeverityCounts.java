// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

/**
 * Counts open operational incidents in each dashboard severity band.
 * Severity intervals are inclusive: LOW 0–29, MEDIUM 30–59, HIGH 60–79,
 * and CRITICAL 80–100.
 *
 * @param low open incidents with severity 0–29
 * @param medium open incidents with severity 30–59
 * @param high open incidents with severity 60–79
 * @param critical open incidents with severity 80–100
 * @param totalOpen total number of open operational incidents
 */
public record RiskIncidentSeverityCounts(long low, long medium, long high, long critical, long totalOpen) {}