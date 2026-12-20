// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.config;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.web.AccountingController;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Verifies Accounting navigation metadata covers its implemented page handlers. */
class AccountingNavigationContributorTest {
    /** Registers each declared page route and validates the contribution using the Platform registry. */
    @Test
    void registersImplementedPagesAndPassesRegistryValidation() {
        ModuleNavigationContributor contributor = new AccountingConfiguration().accountingNavigationContributor();
        List<NavigationEntry> entries = contributor.navigationEntries();
        NavigationEntry ledger = entries.get(0);
        NavigationEntry statements = entries.get(1);
        List<String> ledgerRoutes = List.of("/accounting", "/accounting/journal/{id}", "/accounting/batch/{id}",
                "/accounting/source-journals", "/accounting/consolidation", "/accounting/consolidation/{id}",
                "/accounting/periods/{id}/checklist", "/accounting/accruals");
        List<String> statementRoutes = List.of("/accounting/reports");

        assertEntry(ledger, "accounting", 2, "General Ledger", "/accounting", "ledger", ledgerRoutes);
        assertEntry(statements, "reports", 3, "Financial Statements", "/accounting/reports", "reports",
                statementRoutes);

        Set<String> registeredRoutes = entries.stream()
                .flatMap(entry -> entry.pageRoutePatterns().stream())
                .collect(Collectors.toSet());
        assertEquals(controllerGetMappings(), registeredRoutes);

        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));
        for (NavigationEntry entry : entries) {
            for (String route : entry.pageRoutePatterns()) {
                assertEquals(entry, registry.entryForPageRoute(route).orElseThrow());
            }
        }
    }

    private static void assertEntry(NavigationEntry entry, String id, int order, String label, String href,
                                    String iconKey, List<String> routes) {
        assertEquals(id, entry.id());
        assertEquals("accounting", entry.moduleId());
        assertEquals(NavigationGroup.FINANCE, entry.group());
        assertEquals(order, entry.order());
        assertEquals(label, entry.label());
        assertEquals(href, entry.href());
        assertEquals(iconKey, entry.iconKey());
        assertEquals(routes, entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
    }

    /** Collects Accounting GET page routes, excluding the CSV download. */
    private static Set<String> controllerGetMappings() {
        return Arrays.stream(AccountingController.class.getDeclaredMethods())
                .flatMap(method -> {
                    GetMapping mapping = method.getAnnotation(GetMapping.class);
                    return mapping == null ? Stream.empty() : Arrays.stream(mapping.value());
                })
                .filter(route -> !route.equals("/accounting/reports.csv"))
                .collect(Collectors.toSet());
    }
}