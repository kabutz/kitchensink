// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

/** Quality's explicit stock-disposition decisions; {@code SAMPLE_ACCEPTABLE} alone never releases stock. */
public enum QualityDispositionType {
    /** Places the receipt line's whole quantity on Inventory-owned quality hold. */
    QUARANTINE,
    /** Releases held quantity after an acceptable sample finding and an authorized decision. */
    RELEASE
}
