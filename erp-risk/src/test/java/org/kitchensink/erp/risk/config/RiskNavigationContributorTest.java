// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.config;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.kitchensink.erp.risk.web.RiskController;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Verifies Risk navigation metadata covers its implemented page handlers. */
class RiskNavigationContributorTest {
    /** Registers each declared page route and validates the contribution using the Platform registry. */
    @Test
    void registersImplementedPagesAndPassesRegistryValidation() {
        ModuleNavigationContributor contributor = new RiskConfiguration().riskNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().get(0);
        List<String> expectedRoutes = List.of("/risk", "/risk/items/{id}", "/risk/exposure", "/risk/concentration",
                "/risk/overdue", "/risk/fx", "/risk/obsolete", "/risk/incidents", "/risk/scenarios",
                "/risk/scenarios/{id}", "/risk/scenario-comparisons", "/risk/scenario-comparisons/{id}");

        assertEquals(1, contributor.navigationEntries().size());
        assertEquals("risk", entry.id());
        assertEquals("risk", entry.moduleId());
        assertEquals(NavigationGroup.MANAGEMENT, entry.group());
        assertEquals(0, entry.order());
        assertEquals("Risk", entry.label());
        assertEquals("/risk", entry.href());
        assertEquals("reports", entry.iconKey());
        assertEquals(expectedRoutes, entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(Set.copyOf(expectedRoutes), controllerGetMappings());

        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));
        for (String route : expectedRoutes) {
            assertEquals(entry, registry.entryForPageRoute(route).orElseThrow());
        }
    }

    /** Collects the GET route patterns declared by the Risk page controller. */
    private static Set<String> controllerGetMappings() {
        return Arrays.stream(RiskController.class.getDeclaredMethods())
                .flatMap(method -> {
                    GetMapping mapping = method.getAnnotation(GetMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .collect(Collectors.toSet());
    }
}