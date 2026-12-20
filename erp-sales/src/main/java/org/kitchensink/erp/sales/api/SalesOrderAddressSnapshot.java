// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

/**
 * Immutable CRM address identity, revision and value captured by the checkout source.
 * @param sourceCrmAddressId captured CRM address identifier
 * @param sourceCrmRevision captured CRM address revision
 * @param line1 captured first address line
 * @param line2 captured second address line, or empty
 * @param city captured city
 * @param region captured region or state, or empty
 * @param postalCode captured postal code, or empty
 * @param countryCode captured ISO country code
 */
public record SalesOrderAddressSnapshot(
        long sourceCrmAddressId, int sourceCrmRevision, String line1, String line2,
        String city, String region, String postalCode, String countryCode) {}