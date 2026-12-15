// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

/** Supported persisted quality record categories. */
public enum QualityRecordType {
    /** A recorded quality issue with its originating reference when known. */
    NONCONFORMANCE,
    /** A corrective or preventive action linked to a nonconformance. */
    CAPA,
    /** A complaint history record for a caller-supplied supplier reference. */
    SUPPLIER_COMPLAINT
}