// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Locale;
import java.util.Objects;

/** Evidence-backed request to open a ticket for an already registered installed asset.
 *
 * @param requestKey stable entity-scoped idempotency key
 * @param assetId existing Service installed-asset identifier
 * @param issueCode reported issue category
 * @param description user-reported problem summary
 * @param slaPolicy evidenced positive SLA target
 * @param businessHoursCalendar evidenced local business calendar
 * @param slaEvidenceReference reference to the agreement defining the supplied SLA snapshot
 */
public record ServiceTicketOpenRequest(String requestKey, long assetId, String issueCode, String description,
                                       ServiceSlaPolicy slaPolicy, BusinessHoursCalendar businessHoursCalendar,
                                       String slaEvidenceReference) {
    /** Normalizes issue code and text, then validates the complete ticket request. */
    public ServiceTicketOpenRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(issueCode, "issueCode");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(slaPolicy, "slaPolicy");
        Objects.requireNonNull(businessHoursCalendar, "businessHoursCalendar");
        Objects.requireNonNull(slaEvidenceReference, "slaEvidenceReference");
        requestKey = requestKey.strip();
        issueCode = issueCode.strip().toUpperCase(Locale.ROOT);
        description = description.strip();
        slaEvidenceReference = slaEvidenceReference.strip();
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._/-]{0,79}") || assetId < 1
                || !issueCode.matches("[A-Z0-9][A-Z0-9._-]{0,39}")
                || description.isEmpty() || description.length() > 2000
                || slaEvidenceReference.isEmpty() || slaEvidenceReference.length() > 160
                || businessHoursCalendar.holidays().size() > 366) {
            throw new IllegalArgumentException("Service ticket opening request is invalid");
        }
    }
}