// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.config;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.web.BomRevisionController;
import org.kitchensink.erp.manufacturing.web.ManufacturingController;
import org.kitchensink.erp.manufacturing.web.SchedulingController;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Verifies that Manufacturing navigation metadata covers its implemented page handlers. */
class ManufacturingNavigationContributorTest {
    /** Registers each declared page route and validates the contribution using the Platform registry. */
    @Test
    void registersImplementedPagesAndPassesRegistryValidation() {
        ModuleNavigationContributor contributor = new ManufacturingConfiguration()
                .manufacturingNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().get(0);
        List<String> expectedRoutes = List.of("/manufacturing/work-orders",
                "/manufacturing/work-orders/{workOrderId}", "/manufacturing/boms",
                "/manufacturing/boms/explosion", "/manufacturing/schedule");

        assertEquals("manufacturing", entry.id());
        assertEquals("manufacturing", entry.moduleId());
        assertEquals(NavigationGroup.OPERATIONS, entry.group());
        assertEquals(4, entry.order());
        assertEquals("Manufacturing", entry.label());
        assertEquals("/manufacturing/work-orders", entry.href());
        assertEquals("manufacturing", entry.iconKey());
        assertEquals(expectedRoutes, entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());

        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));
        assertEquals(Set.copyOf(expectedRoutes), controllerGetMappings());
        for (String route : expectedRoutes) {
            assertEquals(entry, registry.entryForPageRoute(route).orElseThrow());
        }
    }

    /** Collects the GET route patterns declared by the Manufacturing page controllers. */
    private static Set<String> controllerGetMappings() {
        return Stream.of(ManufacturingController.class, BomRevisionController.class, SchedulingController.class)
                .flatMap(controller -> Arrays.stream(controller.getDeclaredMethods()))
                .flatMap(method -> {
                    GetMapping mapping = method.getAnnotation(GetMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .collect(Collectors.toSet());
    }
}
