// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.config;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.web.FulfillmentController;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks that fulfillment navigation metadata is valid and owns only implemented page routes. */
class FulfillmentNavigationContributorTest {
    @Test
    void registersItsLivePagesAndPassesPlatformValidation() {
        ModuleNavigationContributor contributor = new FulfillmentConfiguration().fulfillmentNavigationContributor();
        List<NavigationEntry> entries = contributor.navigationEntries();
        assertEquals(1, entries.size());
        NavigationEntry entry = entries.getFirst();

        assertEquals("fulfillment", entry.id());
        assertEquals("fulfillment", entry.moduleId());
        assertEquals(NavigationGroup.OPERATIONS, entry.group());
        assertEquals(2, entry.order());
        assertEquals("Fulfillment", entry.label());
        assertEquals("/fulfillment", entry.href());
        assertEquals("fulfillment", entry.iconKey());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(getRoutes(FulfillmentController.class), Set.copyOf(entry.pageRoutePatterns()));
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