// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

/** Distinguishes the immutable labor and overhead evidence rows produced by an operation confirmation. */
public enum CostKind {
    /** Direct labor accepted for the operation. */
    LABOR,
    /** Overhead absorbed as a percentage of the rounded labor amount. */
    OVERHEAD
}