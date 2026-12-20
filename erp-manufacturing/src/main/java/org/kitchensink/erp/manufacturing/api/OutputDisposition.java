// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

/** Production-output state recorded against planned work-order quantity. */
public enum OutputDisposition {
    /** Conforming output eligible for a separately coordinated Inventory receipt. */
    GOOD,
    /** Output recorded as scrap without a stock receipt. */
    SCRAP,
    /** Output retained once as pending work in progress for a future approved disposition. */
    REWORK
}