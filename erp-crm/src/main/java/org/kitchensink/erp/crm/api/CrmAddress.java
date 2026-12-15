// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/** Current billing, shipping or other address for an account. */
public record CrmAddress(long id, long entityId, long accountId, AddressType type, String line1,
                         String line2, String city, String region, String postalCode, String countryCode,
                         int revision) {}
