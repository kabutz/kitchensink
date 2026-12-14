// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/** Contact details recorded for an account; these fields are never used to send communications. */
public record CrmContact(long id, long entityId, long accountId, String name, String title,
                         String email, String phone, boolean marketingConsent) {}
