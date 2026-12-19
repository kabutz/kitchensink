// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

/**
 * One named, ordered step of a demo load. Convention for content packages: one class per business area, registered
 * as a Spring bean with {@code @Order}, so packages never edit the same file. A part runs in its own transaction and
 * either commits completely or rolls back completely; it must use only the owning modules' public operations.
 */
public interface DemoPart {
    /** @return stable key, at most 60 characters, unique among parts */
    String key();

    /** @return human title shown as the current part, at most 120 characters */
    String title();

    /**
     * Creates this part's records.
     * @param context actor, size, end date, history window and the seeded random source
     * @return the records actually created
     */
    DemoCounts load(DemoLoadContext context);
}
