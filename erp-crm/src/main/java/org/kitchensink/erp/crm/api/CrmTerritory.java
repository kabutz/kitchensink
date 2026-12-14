// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/** Entity-owned territory used for account and pipeline organization. */
public record CrmTerritory(long id, long entityId, String reference, String name, boolean active) {}
