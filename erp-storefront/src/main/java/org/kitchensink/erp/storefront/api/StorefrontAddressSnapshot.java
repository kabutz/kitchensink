// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

/**
 * Immutable CRM address identity, revision and value captured by Storefront at checkout time.
 * @param crmAddressId selected CRM address identifier
 * @param crmRevision selected CRM address revision
 * @param line1 captured first address line
 * @param line2 captured second address line, or empty
 * @param city captured city
 * @param region captured region or state, or empty
 * @param postalCode captured postal code, or empty
 * @param countryCode captured ISO country code
 */
public record StorefrontAddressSnapshot(long crmAddressId, int crmRevision,
                                        String line1, String line2, String city,
                                        String region, String postalCode, String countryCode) {}