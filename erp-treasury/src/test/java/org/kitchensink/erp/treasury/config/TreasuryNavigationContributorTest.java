// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.config;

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
import org.kitchensink.erp.treasury.web.TreasuryController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Treasury navigation metadata covers its implemented page handlers. */
class TreasuryNavigationContributorTest {
    /** Registers each declared page route and validates the contribution using the Platform registry. */
    @Test
    void registersImplementedPagesAndPassesRegistryValidation() {
        ModuleNavigationContributor contributor = new TreasuryConfiguration().treasuryNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().get(0);
        List<String> expectedRoutes = List.of("/treasury", "/treasury/accounts/{id}", "/treasury/statements/{id}",
                "/treasury/statements/preview", "/treasury/charges", "/treasury/charges/{id}",
                "/treasury/batches", "/treasury/batches/{id}",
                "/treasury/transfers", "/treasury/fx-differences", "/treasury/transfers/{id}",
                "/treasury/forecast", "/treasury/reconcile");
        Set<String> expectedGetRoutes = expectedRoutes.stream()
                .filter(route -> !route.equals("/treasury/statements/preview"))
                .collect(Collectors.toSet());

        assertEquals(1, contributor.navigationEntries().size());
        assertEquals("treasury", entry.id());
        assertEquals("treasury", entry.moduleId());
        assertEquals(NavigationGroup.FINANCE, entry.group());
        assertEquals(4, entry.order());
        assertEquals("Treasury", entry.label());
        assertEquals("/treasury", entry.href());
        assertEquals("treasury", entry.iconKey());
        assertEquals(expectedRoutes, entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(expectedGetRoutes, controllerGetMappings());
        assertTrue(controllerPostMappings().contains("/treasury/statements/preview"));

        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));
        for (String route : expectedRoutes) {
            assertEquals(entry, registry.entryForPageRoute(route).orElseThrow());
        }
    }

    /** Collects the GET route patterns declared by the Treasury page controller. */
    private static Set<String> controllerGetMappings() {
        return Arrays.stream(TreasuryController.class.getDeclaredMethods())
                .flatMap(method -> {
                    GetMapping mapping = method.getAnnotation(GetMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .collect(Collectors.toSet());
    }

    private static Set<String> controllerPostMappings() {
        return Arrays.stream(TreasuryController.class.getDeclaredMethods())
                .flatMap(method -> {
                    PostMapping mapping = method.getAnnotation(PostMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .collect(Collectors.toSet());
    }
}