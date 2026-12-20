// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Workforce navigation metadata against live GET mappings and Platform validation. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_navigation_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.aop.proxy-target-class=false"
})
class WorkforceNavigationContributorTest {
    @Autowired
    @Qualifier("workforceNavigationContributor")
    private ModuleNavigationContributor contributor;

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void registersOnlyImplementedGetRoutesAndPassesNavigationRegistryValidation() {
        List<NavigationEntry> entries = contributor.navigationEntries();
        assertEquals(1, entries.size());
        NavigationEntry entry = entries.get(0);
        assertEquals("workforce", entry.id());
        assertEquals("workforce", entry.moduleId());
        assertEquals(NavigationGroup.PEOPLE_PROJECTS, entry.group());
        assertEquals(1, entry.order());
        assertEquals("Workforce", entry.label());
        assertEquals("/workforce", entry.href());
        assertEquals("customers", entry.iconKey());
        assertEquals(List.of("/workforce"), entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());

        Set<String> getRoutePatterns = new HashSet<>();
        handlerMapping.getHandlerMethods().forEach((mapping, handler) -> {
            if (mapping.getMethodsCondition().getMethods().contains(RequestMethod.GET)) {
                getRoutePatterns.addAll(mapping.getPatternValues());
            }
        });
        assertTrue(getRoutePatterns.containsAll(entry.pageRoutePatterns()),
                "Every Workforce navigation pattern must match an implemented GET handler");
        assertDoesNotThrow(() -> new NavigationRegistry(List.of(contributor)));
    }
}