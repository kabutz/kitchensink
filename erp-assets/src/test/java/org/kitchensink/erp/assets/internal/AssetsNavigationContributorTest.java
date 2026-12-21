// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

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

/** Verifies Fixed Assets navigation metadata against live page mappings and Platform validation. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_navigation_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
class AssetsNavigationContributorTest {
    @Autowired
    @Qualifier("assetsNavigationContributor")
    private ModuleNavigationContributor contributor;

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void registersImplementedPageRoutesAndPassesNavigationRegistryValidation() {
        List<NavigationEntry> entries = contributor.navigationEntries();
        assertEquals(1, entries.size());
        NavigationEntry entry = entries.get(0);
        assertEquals("assets", entry.id());
        assertEquals("assets", entry.moduleId());
        assertEquals(NavigationGroup.FINANCE, entry.group());
        assertEquals(6, entry.order());
        assertEquals("Fixed Assets", entry.label());
        assertEquals("/assets", entry.href());
        assertEquals("entity", entry.iconKey());
        assertEquals(List.of("/assets", "/assets/{assetId}/transfers", "/assets/{assetId}/disposals"),
                entry.pageRoutePatterns());
        assertEquals(Actor.Role.VIEWER, entry.minimumRole());
        assertEquals(NavigationAvailability.AVAILABLE, entry.availability());

        Set<String> pageRoutePatterns = new HashSet<>();
        handlerMapping.getHandlerMethods().forEach((mapping, handler) -> {
            if (mapping.getMethodsCondition().getMethods().contains(RequestMethod.GET)
                    || mapping.getMethodsCondition().getMethods().contains(RequestMethod.POST)) {
                pageRoutePatterns.addAll(mapping.getPatternValues());
            }
        });
        assertTrue(pageRoutePatterns.containsAll(entry.pageRoutePatterns()),
                "Every Fixed Assets navigation pattern must match an implemented page handler");
        assertDoesNotThrow(() -> new NavigationRegistry(List.of(contributor)));
    }
}