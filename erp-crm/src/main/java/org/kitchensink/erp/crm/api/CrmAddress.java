// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/**
 * Current billing, shipping or other address for an account.
 *
 * @param id generated identifier for this address
 * @param entityId identifier of the legal entity that owns the address
 * @param accountId identifier of the account to which the address belongs
 * @param type business purpose of the address
 * @param line1 required first street-address line
 * @param line2 optional second street-address line, represented by an empty string when omitted
 * @param city required city or locality
 * @param region optional state, province, or region, represented by an empty string when omitted
 * @param postalCode required postal or ZIP code
 * @param countryCode two-letter uppercase country code
 * @param revision current one-based address revision, incremented when its values change
 */
public record CrmAddress(long id, long entityId, long accountId, AddressType type, String line1,
                         String line2, String city, String region, String postalCode, String countryCode,
                         int revision) {}
