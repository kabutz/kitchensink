// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/** Entity-owned optional journal-line dimension. */
public record CostCenter(long id, long entityId, String code, String name, boolean active) {}
