// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/** Controllable UTC clock shared by the quotation, Sales, Pricing and Reporting test owners. */
final class ReportingTestClock extends Clock {
    private final AtomicReference<Instant> instant;
    private final ZoneId zone;

    ReportingTestClock(Instant initialInstant) {
        this(initialInstant, ZoneOffset.UTC);
    }

    private ReportingTestClock(Instant initialInstant, ZoneId zone) {
        this.instant = new AtomicReference<>(Objects.requireNonNull(initialInstant));
        this.zone = Objects.requireNonNull(zone);
    }

    void setInstant(Instant newInstant) {
        instant.set(Objects.requireNonNull(newInstant));
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId requestedZone) {
        return zone.equals(requestedZone) ? this : new ReportingTestClock(instant(), requestedZone);
    }

    @Override
    public Instant instant() {
        return instant.get();
    }
}