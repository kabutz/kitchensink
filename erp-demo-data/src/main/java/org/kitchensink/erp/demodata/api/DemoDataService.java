// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;
import java.time.LocalDate;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;
/** Administrator-only, global fictional dataset onboarding, never automatic on startup. */
public interface DemoDataService {
    /** Creates all supported fixtures atomically; identical retries return the original manifest.
     * @param actor registered local administrator
     * @param profile explicit master-data volume
     * @param referenceDate fixed scenario date; changing an existing run is rejected
     * @return completed manifest
     */
    DemoRun seed(Actor actor, DemoProfile profile, LocalDate referenceDate);
    /** Reads the completed manifest, or empty before the first successful load. */
    Optional<DemoRun> current(Actor actor);
}
