// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.config;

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
import org.kitchensink.erp.receivables.web.ReceivablesController;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Verifies Receivables navigation metadata covers its implemented page handlers. */
class ReceivablesNavigationContributorTest {
    /** Registers each declared page route and validates the contribution using the Platform registry. */
    @Test
    void registersImplementedPagesAndPassesRegistryValidation() {
        ModuleNavigationContributor contributor = new ReceivablesConfiguration().receivablesNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().get(0);
        List<String> expectedRoutes = List.of("/receivables", "/receivables/invoices/{id}",
                "/receivables/debits/{id}", "/receivables/credits/{id}", "/receivables/payments",
                "/receivables/payments/{id}", "/receivables/aging", "/receivables/collections",
                "/receivables/statements", "/receivables/dunning");

        assertEquals(1, contributor.navigationEntries().size());
        assertEquals("receivables", entry.id());
        assertEquals("receivables", entry.moduleId());
        assertEquals(NavigationGroup.FINANCE, entry.group());
        assertEquals(0, entry.order());
        assertEquals("Accounts Receivable", entry.label());
        assertEquals("/receivables", entry.href());
        assertEquals("receivables", entry.iconKey());
        assertEquals(expectedRoutes, entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(Set.copyOf(expectedRoutes), controllerGetMappings());

        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));
        for (String route : expectedRoutes) {
            assertEquals(entry, registry.entryForPageRoute(route).orElseThrow());
        }
    }

    /** Collects Receivables GET page routes, excluding the standalone invoice-print view. */
    private static Set<String> controllerGetMappings() {
        return Arrays.stream(ReceivablesController.class.getDeclaredMethods())
                .flatMap(method -> {
                    GetMapping mapping = method.getAnnotation(GetMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .filter(route -> !route.endsWith("/print"))
                .collect(Collectors.toSet());
    }
}