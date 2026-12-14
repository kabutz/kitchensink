// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/**
 * A fictional legal entity owned by the platform module.
 * @param id stable entity identifier
 * @param code unique uppercase reference
 * @param name display name
 * @param currency functional ISO currency code
 */
public record LegalEntity(long id, String code, String name, String currency) {}
