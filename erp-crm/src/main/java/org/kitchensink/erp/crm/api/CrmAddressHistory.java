// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/** Immutable prior address values preserved before an address edit. */
public record CrmAddressHistory(long addressId, int revision, AddressType type, String line1,
                                String line2, String city, String region, String postalCode,
                                String countryCode, String changedBy, Instant changedAt) {}
