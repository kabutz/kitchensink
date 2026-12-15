// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

/** Payment outcomes available in the local simulator; no payment credentials are collected. */
public enum StorefrontPaymentOutcome {
    /** Records a declined simulation without creating a paid order. */
    DECLINED,
    /** Records an approved simulation pending Workflow order and stock integration. */
    APPROVED
}
