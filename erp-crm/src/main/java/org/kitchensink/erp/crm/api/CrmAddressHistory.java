// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/**
 * Immutable prior address values preserved before an address edit.
 *
 * @param addressId identifier of the address whose previous values were saved
 * @param revision one-based revision number of this historical address snapshot
 * @param type business purpose recorded for this revision
 * @param line1 first street-address line at this revision
 * @param line2 second street-address line at this revision; empty when none was recorded
 * @param city city or locality at this revision
 * @param region state, province, or region at this revision; empty when none was recorded
 * @param postalCode postal or ZIP code at this revision
 * @param countryCode two-letter country code at this revision
 * @param changedBy identifier of the local persona that replaced these address values
 * @param changedAt instant when this revision was preserved in history
 */
public record CrmAddressHistory(long addressId, int revision, AddressType type, String line1,
                                String line2, String city, String region, String postalCode,
                                String countryCode, String changedBy, Instant changedAt) {}
