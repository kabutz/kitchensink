// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import org.kitchensink.erp.demodata.api.DemoProfile;

/** Seed-safety regressions at the Small size; slow set (-Pslow). */
@org.junit.jupiter.api.Tag("slow")
class DemoDataSeedSafetyTest extends AbstractSeedSafetyTest {
    @Override DemoProfile profile() { return DemoProfile.SMALL; }
    @Override DemoProfile conflicting() { return DemoProfile.MEDIUM; }
    @Override int skus() { return 1_200; }
    @Override int accounts() { return 860; }
}
