// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.config;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies the demo-data module registers its page for administrators only. */
class DemoDataNavigationContributorTest {
    @Test
    void registersAdminOnlyManagementPageAndFiltersViewerNavigation() {
        ModuleNavigationContributor contributor = new DemoDataConfiguration().demoDataNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().getFirst();
        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));

        assertEquals("demo-data", entry.id());
        assertEquals("demo-data", entry.moduleId());
        assertEquals(NavigationGroup.MANAGEMENT, entry.group());
        assertEquals(3, entry.order());
        assertEquals("Demo data", entry.label());
        assertEquals("/demo-data", entry.href());
        assertEquals(List.of("/demo-data"), entry.pageRoutePatterns());
        assertEquals(Actor.Role.ADMIN, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(entry, registry.entryForPageRoute("/demo-data").orElseThrow());
        assertEquals(List.of(entry), registry.navigationEntries(new Actor("admin", Actor.Role.ADMIN)));
        assertTrue(registry.navigationEntries(new Actor("viewer", Actor.Role.VIEWER)).isEmpty());
    }
}