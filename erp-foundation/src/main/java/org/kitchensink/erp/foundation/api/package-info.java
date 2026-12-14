// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/**
 * Shared public value types and cross-module contracts.
 *
 * <p>Use {@link java.time.LocalDate} for business document dates, UTC
 * {@link java.time.Instant} for events, and an injected {@link java.time.Clock} for
 * deterministic time-dependent behavior. Money and quantities remain exact until a
 * business boundary explicitly chooses its rounding or unit-conversion policy.</p>
 */
package org.kitchensink.erp.foundation.api;
