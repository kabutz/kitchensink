// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.SplittableRandom;
import java.util.function.Consumer;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;

/**
 * Everything a part may depend on. All randomness comes from {@link #random(String)}, which uses a stable content
 * seed, size and end date, never the wall clock, so recipe-only updates do not reshuffle unchanged demo content.
 * @param actor registered local administrator performing the load
 * @param profile selected size
 * @param endDate last day of the history; no completed transaction may be dated after it
 * @param clock controlled clock for operations that insist on the current date
 * @param version loader version
 * @param scenarioSink registers a guided scenario; the engine assigns its number in registration order
 */
public record DemoLoadContext(Actor actor, DemoProfile profile, LocalDate endDate, Clock clock, String version,
                              Consumer<DemoScenario> scenarioSink) {
    /** Bump only when an approved recipe change intentionally reshuffles deterministic demo content. */
    private static final String CONTENT_SEED_VERSION = "loader-engine-v18";

    /** @return first day of the 24-month history that ends on {@link #endDate()} */
    public LocalDate historyStartsOn() {
        return endDate.minusMonths(24).plusDays(1);
    }

    /**
     * Returns a generator for one part. Each part derives its own stream from the stable content seed, size and end
     * date, so accounting-only recipe releases do not reshuffle otherwise unchanged fictional content.
     * @param partKey stable key of the calling part
     * @return a new generator positioned at the start of the part's stream
     */
    public SplittableRandom random(String partKey) {
        return new SplittableRandom(seed(CONTENT_SEED_VERSION, profile, endDate) ^ hash(partKey));
    }

    /** Seed shared by all parts: a function of version, size and end date. */
    static long seed(String version, DemoProfile profile, LocalDate endDate) {
        return hash(version + "|" + profile + "|" + endDate);
    }

    private static long hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest).getLong();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Required SHA-256 is unavailable.", ex);
        }
    }
}
