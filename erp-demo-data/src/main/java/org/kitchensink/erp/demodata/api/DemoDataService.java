// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;
import java.time.LocalDate;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;
/** Administrator-only, global fictional dataset onboarding, never automatic on startup. */
public interface DemoDataService {
    /**
     * Loads the named parts in order, each in its own transaction, and returns the completed manifest. A failed or
     * interrupted load keeps its committed parts, is never reported complete and is continued by repeating the call
     * with the same size and end date; the failed part's own changes are rolled back, so nothing is duplicated.
     * Repeating a completed load returns the original manifest; another size or end date is rejected and needs a
     * fresh database.
     * @param actor registered local administrator
     * @param profile explicit size; Big and Huge are not loadable yet
     * @param endDate last day of the 24-month history, not in the future
     * @return completed manifest
     */
    DemoRun seed(Actor actor, DemoProfile profile, LocalDate endDate);

    /** Reads the persisted progress of the current load.
     * @param actor registered local administrator
     * @return progress, with state {@code NOT_STARTED} before the first load
     */
    DemoProgress progress(Actor actor);

    /** @return the end date used when none is chosen: the current day of the controlled clock */
    LocalDate defaultEndDate();
    /** Reads the completed manifest, or empty before the first successful load. */
    Optional<DemoRun> current(Actor actor);
}
