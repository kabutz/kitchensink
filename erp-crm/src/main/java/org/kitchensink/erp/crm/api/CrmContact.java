// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/**
 * Contact details recorded for an account; these fields are never used to send communications.
 *
 * @param id generated identifier for this contact
 * @param entityId identifier of the legal entity that owns the contact
 * @param accountId identifier of the account to which the contact belongs
 * @param name required contact name
 * @param title optional job title, represented by an empty string when omitted
 * @param email optional validated email address, represented by an empty string when omitted
 * @param phone optional phone number, represented by an empty string when omitted
 * @param marketingConsent whether explicit marketing consent is recorded for this contact
 */
public record CrmContact(long id, long entityId, long accountId, String name, String title,
                         String email, String phone, boolean marketingConsent) {}
