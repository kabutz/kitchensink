// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies composed module navigation metadata against live MVC page mappings. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:module_navigation_routes;DB_CLOSE_DELAY=-1"
})
class ModuleNavigationContributorRouteTest {
    private static final Set<String> MODULES = Set.of(
            "crm", "catalog", "pricing", "quotations", "sales", "subscriptions", "storefront", "platform");

    @Autowired
    private List<ModuleNavigationContributor> contributors;

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    /** Validates every contribution, role filter and registered normal-page route. */
    @Test
    void contributorsRegisterOnlyMappedPageRoutes() {
        assertEquals(8, contributors.size());
        NavigationRegistry registry = new NavigationRegistry(contributors);
        List<NavigationEntry> administratorEntries = registry.navigationEntries(
                new Actor("admin", Actor.Role.ADMIN));
        List<String> administratorIds = administratorEntries.stream().map(NavigationEntry::id).toList();
        assertEquals(List.of("dashboard", "crm", "catalog", "pricing", "quotations", "sales", "storefront",
                "subscriptions", "settings", "entities", "personas", "audit", "attachments"),
                administratorIds);
        assertEquals(List.of("dashboard", "crm", "catalog", "pricing", "quotations", "sales", "storefront",
                "subscriptions", "settings", "attachments"), registry.navigationEntries(
                new Actor("viewer", Actor.Role.VIEWER)).stream().map(NavigationEntry::id).toList());
        assertEquals(MODULES, administratorEntries.stream().map(NavigationEntry::moduleId).collect(Collectors.toSet()));

        Map<String, Set<String>> registeredRoutes = new HashMap<>();
        for (NavigationEntry entry : administratorEntries) {
            registeredRoutes.computeIfAbsent(entry.moduleId(), ignored -> new HashSet<>())
                    .addAll(entry.pageRoutePatterns());
        }
        Map<String, Set<String>> livePageRoutes = livePageRoutesByModule();
        livePageRoutes.get("quotations").remove("/quotations/{id}/proposal");
        livePageRoutes.get("platform").remove("/about");
        livePageRoutes.get("platform").remove("/ui-gallery");
        assertEquals(livePageRoutes, registeredRoutes);
        for (NavigationEntry entry : administratorEntries) {
            assertTrue(livePageRoutes.get(entry.moduleId()).contains(entry.href()),
                    () -> "Landing route is not an implemented page: " + entry.href());
        }
    }

    private Map<String, Set<String>> livePageRoutesByModule() {
        Map<String, Set<String>> routes = new HashMap<>();
        handlerMapping.getHandlerMethods().forEach((mapping, handler) -> {
            if (!mapping.getMethodsCondition().getMethods().contains(RequestMethod.GET)
                    || handler.getMethod().getReturnType() != String.class
                    || AnnotatedElementUtils.hasAnnotation(handler.getMethod(), ResponseBody.class)
                    || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), ResponseBody.class)) {
                return;
            }
            String moduleId = moduleId(handler.getBeanType().getPackageName());
            if (moduleId != null) {
                routes.computeIfAbsent(moduleId, ignored -> new HashSet<>()).addAll(mapping.getPatternValues());
            }
        });
        return routes;
    }

    private String moduleId(String packageName) {
        if (packageName.equals("org.kitchensink.erp.app")) {
            return "platform";
        }
        return MODULES.stream()
                .filter(module -> packageName.startsWith("org.kitchensink.erp." + module + "."))
                .findFirst()
                .orElse(null);
    }
}