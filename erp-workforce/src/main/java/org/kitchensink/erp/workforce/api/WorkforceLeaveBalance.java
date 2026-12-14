// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/**
 * Deterministic annual leave balance in whole working days for one calendar year.
 * @param employeeId entity-owned employee
 * @param allowanceDays annual employee allowance
 * @param reservedDays weekdays in submitted leave requests
 * @param usedDays weekdays in approved leave requests
 * @param remainingDays allowance minus reserved and used days
 */
public record WorkforceLeaveBalance(long employeeId, int allowanceDays, int reservedDays,
                                    int usedDays, int remainingDays) {
}