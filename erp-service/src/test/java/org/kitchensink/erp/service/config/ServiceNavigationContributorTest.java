// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.config;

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
import org.kitchensink.erp.service.web.MaintenancePlanController;
import org.kitchensink.erp.service.web.ServiceController;
import org.kitchensink.erp.service.web.ServiceRmaController;
import org.kitchensink.erp.service.web.ServiceTicketController;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Verifies that Service navigation metadata covers its implemented page handlers. */
class ServiceNavigationContributorTest {
    /** Registers each declared page route and validates the contribution using the Platform registry. */
    @Test
    void registersImplementedPagesAndPassesRegistryValidation() {
        ModuleNavigationContributor contributor = new ServiceConfiguration().serviceNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().get(0);
        List<String> expectedRoutes = List.of("/service/tickets", "/service/tickets/{ticketId}",
                "/service/assets", "/service/assets/{assetId}", "/service/maintenance",
                "/service/maintenance/{planId}", "/service/rmas", "/service/rmas/{rmaId}");

        assertEquals("service", entry.id());
        assertEquals("service", entry.moduleId());
        assertEquals(NavigationGroup.OPERATIONS, entry.group());
        assertEquals(6, entry.order());
        assertEquals("Service", entry.label());
        assertEquals("/service/tickets", entry.href());
        assertEquals("service", entry.iconKey());
        assertEquals(expectedRoutes, entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());

        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));
        assertEquals(Set.copyOf(expectedRoutes), controllerGetMappings());
        for (String route : expectedRoutes) {
            assertEquals(entry, registry.entryForPageRoute(route).orElseThrow());
        }
    }

    /** Collects the GET route patterns declared by the Service page controllers. */
    private static Set<String> controllerGetMappings() {
        return Stream.of(ServiceController.class, ServiceTicketController.class,
                        MaintenancePlanController.class, ServiceRmaController.class)
                .flatMap(controller -> Arrays.stream(controller.getDeclaredMethods()))
                .flatMap(method -> {
                    GetMapping mapping = method.getAnnotation(GetMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .collect(Collectors.toSet());
    }
}
