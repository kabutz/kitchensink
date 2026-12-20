// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.config;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.web.PayablesController;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Verifies Payables navigation metadata covers its implemented page handlers. */
class PayablesNavigationContributorTest {
    /** Registers each declared page route and validates the contribution using the Platform registry. */
    @Test
    void registersImplementedPagesAndPassesRegistryValidation() {
        ModuleNavigationContributor contributor = new PayablesConfiguration().payablesNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().get(0);
        List<String> expectedRoutes = List.of("/payables", "/payables/invoices/{id}", "/payables/payments",
                "/payables/payments/{id}", "/payables/aging", "/payables/proposals",
                "/payables/proposals/{id}", "/payables/statements");

        assertEquals(1, contributor.navigationEntries().size());
        assertEquals("payables", entry.id());
        assertEquals("payables", entry.moduleId());
        assertEquals(NavigationGroup.FINANCE, entry.group());
        assertEquals(1, entry.order());
        assertEquals("Accounts Payable", entry.label());
        assertEquals("/payables", entry.href());
        assertEquals("payables", entry.iconKey());
        assertEquals(expectedRoutes, entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(Set.copyOf(expectedRoutes), controllerGetMappings());

        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));
        for (String route : expectedRoutes) {
            assertEquals(entry, registry.entryForPageRoute(route).orElseThrow());
        }
    }

    /** Collects the GET route patterns declared by the Payables page controller. */
    private static Set<String> controllerGetMappings() {
        return Arrays.stream(PayablesController.class.getDeclaredMethods())
                .flatMap(method -> {
                    GetMapping mapping = method.getAnnotation(GetMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .collect(Collectors.toSet());
    }
}