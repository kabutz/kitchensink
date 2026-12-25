// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.lang.reflect.Method;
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
import org.kitchensink.erp.reporting.web.ReportingController;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Verifies Reporting navigation metadata against live page handlers and Platform validation. */
class ReportingNavigationContributorTest {
    private static final List<String> PAGE_ROUTES = List.of("/reporting/project-margin",
            "/reporting/financial-dashboard", "/reporting/inventory-aging", "/reporting/overdue-balances",
            "/reporting/manufacturing-yield", "/reporting/procurement-spend",
            "/reporting/workforce-utilization", "/reporting/service-sla",
            "/reporting/quote-conversion", "/reporting/quote-conversion/orders",
            "/reporting/sales-channel-customer-product", "/reporting/recurring-revenue",
            "/reporting/cash-conversion-cycle", "/reporting/quality-defects", "/reporting/inventory-turns");

    /** Registers only shell pages, excluding the Reporting print and CSV companions. */
    @Test
    void registersOnlyImplementedPagesAndPassesNavigationRegistryValidation() {
        ModuleNavigationContributor contributor = new ReportingAutoConfiguration().reportingNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().getFirst();

        assertEquals("reporting", entry.id());
        assertEquals("reporting", entry.moduleId());
        assertEquals(NavigationGroup.MANAGEMENT, entry.group());
        assertEquals(2, entry.order());
        assertEquals("Reports", entry.label());
        assertEquals("/reporting/project-margin", entry.href());
        assertEquals("reports", entry.iconKey());
        assertEquals(PAGE_ROUTES, entry.pageRoutePatterns());
        assertEquals(Actor.Role.ADMIN, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());
        assertEquals(Set.copyOf(PAGE_ROUTES), implementedPageGetMappings());

        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));
        for (String route : PAGE_ROUTES) {
            assertEquals(entry, registry.entryForPageRoute(route).orElseThrow());
        }
        assertEquals(List.of(), registry.navigationEntries(new Actor("viewer", Actor.Role.VIEWER)));
        assertEquals(List.of(entry), registry.navigationEntries(new Actor("admin", Actor.Role.ADMIN)));
    }

    /** Collects view-returning Reporting GET handlers, excluding the explicit print-view exception. */
    private static Set<String> implementedPageGetMappings() {
        return Arrays.stream(ReportingController.class.getDeclaredMethods())
                .flatMap(ReportingNavigationContributorTest::pageRoutes)
                .collect(Collectors.toSet());
    }

    private static Stream<String> pageRoutes(Method method) {
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        if (mapping == null || method.getReturnType() != String.class) return Stream.empty();
        return Arrays.stream(mapping.value()).filter(route -> !route.endsWith("/print"));
    }
}