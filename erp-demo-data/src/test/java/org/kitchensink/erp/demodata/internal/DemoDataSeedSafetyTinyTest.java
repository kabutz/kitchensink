// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import org.kitchensink.erp.demodata.api.DemoProfile;

/** Seed-safety regressions at the test-only TINY size; part of the normal build. */
class DemoDataSeedSafetyTinyTest extends AbstractSeedSafetyTest {
    @Override DemoProfile profile() { return DemoProfile.TINY; }
    @Override DemoProfile conflicting() { return DemoProfile.SMALL; }
    @Override int skus() { return 66; }
    @Override int accounts() { return 36; }
}
