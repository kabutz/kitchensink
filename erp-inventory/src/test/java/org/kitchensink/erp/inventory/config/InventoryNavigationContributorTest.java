// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.config;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.web.InventoryController;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks that inventory navigation metadata is valid and owns only implemented page routes. */
class InventoryNavigationContributorTest {
    @Test
    void registersItsLivePagesAndPassesPlatformValidation() {
        ModuleNavigationContributor contributor = new InventoryConfiguration().inventoryNavigationContributor();
        List<NavigationEntry> entries = contributor.navigationEntries();
        assertEquals(1, entries.size());
        NavigationEntry entry = entries.getFirst();

        assertEquals("inventory", entry.id());
        assertEquals("inventory", entry.moduleId());
        assertEquals(NavigationGroup.OPERATIONS, entry.group());
        assertEquals(0, entry.order());
        assertEquals("Inventory", entry.label());
        assertEquals("/inventory", entry.href());
        assertEquals("inventory", entry.iconKey());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(getRoutes(InventoryController.class), Set.copyOf(entry.pageRoutePatterns()));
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