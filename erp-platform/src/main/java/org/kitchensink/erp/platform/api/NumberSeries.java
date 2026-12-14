// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/**
 * An entity-owned document number series.
 * @param code series identifier
 * @param prefix prefix used in generated references
 * @param nextValue next sequence value; 1000000000 denotes exhaustion
 */
public record NumberSeries(String code, String prefix, long nextValue) {}
