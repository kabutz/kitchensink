// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.config;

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
import org.kitchensink.erp.procurement.web.ProcurementController;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks that procurement navigation metadata is valid and owns only implemented page routes. */
class ProcurementNavigationContributorTest {
    @Test
    void registersItsLivePagesAndPassesPlatformValidation() {
        ModuleNavigationContributor contributor = new ProcurementConfiguration().procurementNavigationContributor();
        List<NavigationEntry> entries = contributor.navigationEntries();
        assertEquals(1, entries.size());
        NavigationEntry entry = entries.getFirst();

        assertEquals("procurement", entry.id());
        assertEquals("procurement", entry.moduleId());
        assertEquals(NavigationGroup.OPERATIONS, entry.group());
        assertEquals(1, entry.order());
        assertEquals("Procurement", entry.label());
        assertEquals("/procurement", entry.href());
        assertEquals("procurement", entry.iconKey());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(getRoutes(ProcurementController.class), Set.copyOf(entry.pageRoutePatterns()));
        assertDoesNotThrow(() -> new NavigationRegistry(List.of(contributor)));
    }

    private static Set<String> getRoutes(Class<?> controller) {
        return Arrays.stream(controller.getDeclaredMethods())
                .flatMap(method -> {
                    GetMapping mapping = method.getAnnotation(GetMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .collect(Collectors.toUnmodifiableSet());
    }
}