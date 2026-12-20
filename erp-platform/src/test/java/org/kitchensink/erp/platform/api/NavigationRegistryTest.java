// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Behavioral tests for the platform-owned navigation contract. */
class NavigationRegistryTest {
    /** Combines module metadata, applies visibility and resolves only exact route patterns. */
    @Test
    void registersAndFiltersNavigationEntries() {
        NavigationEntry admin = entry("settings", "settings", NavigationGroup.ADMINISTRATION, 1,
                "/settings", List.of("/settings"), Actor.Role.ADMIN, NavigationAvailability.AVAILABLE);
        NavigationEntry viewer = entry("dashboard", "platform", NavigationGroup.OVERVIEW, 1,
                "/", List.of("/", "/home"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationRegistry registry = new NavigationRegistry(List.of(() -> List.of(admin, viewer)));

        assertEquals(List.of(viewer), registry.navigationEntries(new Actor("viewer", Actor.Role.VIEWER)));
        assertEquals(List.of(viewer, admin), registry.navigationEntries(new Actor("admin", Actor.Role.ADMIN)));
        assertEquals(viewer, registry.entryForPageRoute("/home").orElseThrow());
        assertTrue(registry.entryForPageRoute("/home/1").isEmpty());
    }

    /** Rejects missing or incomplete contributor and actor data while allowing unmatched routes. */
    @Test
    void handlesMissingContributorsActorsAndRoutes() {
        assertThrows(IllegalArgumentException.class, () -> new NavigationRegistry(null));
        assertThrows(IllegalArgumentException.class,
                () -> new NavigationRegistry(Collections.singletonList((ModuleNavigationContributor) null)));
        assertThrows(IllegalArgumentException.class, () -> new NavigationRegistry(List.of(() -> null)));
        assertThrows(IllegalArgumentException.class, () -> new NavigationRegistry(
                List.of(() -> Collections.<NavigationEntry>singletonList(null))));

        NavigationRegistry registry = registry();
        assertThrows(IllegalArgumentException.class, () -> registry.navigationEntries(null));
        assertThrows(IllegalArgumentException.class,
                () -> registry.navigationEntries(new Actor("viewer", null)));
        assertTrue(registry.entryForPageRoute(null).isEmpty());
    }

    /** Rejects duplicate entry identifiers regardless of route ownership. */
    @Test
    void rejectsDuplicateEntryIds() {
        NavigationEntry first = entry("same", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "/crm", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry second = entry("same", "sales", NavigationGroup.CUSTOMERS_SALES, 2,
                "/sales", List.of("/sales"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);

        assertThrows(IllegalArgumentException.class, () -> registry(first, second));
    }

    /** Rejects page patterns owned by different entries. */
    @Test
    void rejectsDuplicateRouteOwnership() {
        NavigationEntry first = entry("first", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "/crm", List.of("/crm", "/shared/{id}"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry second = entry("second", "sales", NavigationGroup.CUSTOMERS_SALES, 2,
                "/sales", List.of("/sales", "/shared/{id}"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);

        assertThrows(IllegalArgumentException.class, () -> registry(first, second));
    }

    /** Requires available entries to have a concrete registered landing route and a bundled icon. */
    @Test
    void rejectsDeadAvailableLinksAndUnknownIcons() {
        NavigationEntry deadLink = entry("dead", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                null, List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry externalLink = entry("external", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "https://example.test/crm", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry unlistedLanding = entry("unlisted", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "/crm/home", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry malformedUri = entry("malformed", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "/crm/%ZZ", List.of("/crm/%ZZ"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry noPageRoutes = entry("no-pages", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "/crm", List.of(), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry unknownIcon = new NavigationEntry("icon", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "CRM", "/crm", "not-in-sprite", List.of("/crm"), Actor.Role.VIEWER,
                NavigationAvailability.AVAILABLE);
        NavigationEntry blankIcon = new NavigationEntry("blank-icon", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "CRM", "/crm", " ", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);

        assertThrows(IllegalArgumentException.class, () -> registry(deadLink));
        assertThrows(IllegalArgumentException.class, () -> registry(externalLink));
        assertThrows(IllegalArgumentException.class, () -> registry(unlistedLanding));
        assertThrows(IllegalArgumentException.class, () -> registry(malformedUri));
        assertThrows(IllegalArgumentException.class, () -> registry(noPageRoutes));
        assertThrows(IllegalArgumentException.class, () -> registry(unknownIcon));
        assertThrows(IllegalArgumentException.class, () -> registry(blankIcon));
    }

    /** Rejects blank identifiers, negative ordering and malformed page patterns. */
    @Test
    void rejectsMalformedNavigationMetadata() {
        NavigationEntry blankId = entry(" ", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "/crm", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry negativeOrder = entry("negative", "crm", NavigationGroup.CUSTOMERS_SALES, -1,
                "/crm", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        NavigationEntry relativePattern = entry("relative", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "/crm", List.of("crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        List<NavigationEntry> invalidMetadata = List.of(
                new NavigationEntry(null, "crm", NavigationGroup.CUSTOMERS_SALES, 1, "CRM", "/crm",
                        "dashboard", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE),
                new NavigationEntry("module", null, NavigationGroup.CUSTOMERS_SALES, 1, "CRM", "/crm",
                        "dashboard", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE),
                new NavigationEntry("group", "crm", null, 1, "CRM", "/crm", "dashboard",
                        List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE),
                new NavigationEntry("label", "crm", NavigationGroup.CUSTOMERS_SALES, 1, null, "/crm",
                        "dashboard", List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE),
                new NavigationEntry("role", "crm", NavigationGroup.CUSTOMERS_SALES, 1, "CRM", "/crm",
                        "dashboard", List.of("/crm"), null, NavigationAvailability.AVAILABLE),
                new NavigationEntry("availability", "crm", NavigationGroup.CUSTOMERS_SALES, 1, "CRM", "/crm",
                        "dashboard", List.of("/crm"), Actor.Role.VIEWER, null));

        assertThrows(IllegalArgumentException.class, () -> registry(blankId));
        assertThrows(IllegalArgumentException.class, () -> registry(negativeOrder));
        assertThrows(IllegalArgumentException.class, () -> registry(relativePattern));
        invalidMetadata.forEach(entry -> assertThrows(IllegalArgumentException.class, () -> registry(entry)));
        for (String pattern : List.of("", "//external", "/path//segment", "/path?query", "/path#fragment",
                "/path\\segment", "/path with-space")) {
            NavigationEntry invalidPattern = entry("pattern", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                    "/landing", List.of(pattern), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
            assertThrows(IllegalArgumentException.class, () -> registry(invalidPattern));
        }
        for (String href : List.of("relative", "//external.test", "/crm/{id}", "/crm?sort=name", "/crm#top")) {
            NavigationEntry invalidHref = entry("href", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                    href, List.of("/crm"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
            assertThrows(IllegalArgumentException.class, () -> registry(invalidHref));
        }
    }

    /** Allows an unavailable placeholder only when it has neither a link nor page patterns. */
    @Test
    void validatesUnavailableEntries() {
        NavigationEntry unavailable = new NavigationEntry("quality", "quality", NavigationGroup.OPERATIONS, 1,
                "Quality", null, "dashboard", List.of(), Actor.Role.VIEWER, NavigationAvailability.UNAVAILABLE);
        NavigationRegistry registry = registry(unavailable);
        NavigationEntry otherModule = new NavigationEntry("crm", "crm", NavigationGroup.CUSTOMERS_SALES, 1,
                "CRM", null, "dashboard", List.of(), Actor.Role.VIEWER, NavigationAvailability.UNAVAILABLE);
        NavigationEntry wrongId = new NavigationEntry("quality-placeholder", "quality", NavigationGroup.OPERATIONS, 1,
                "Quality", null, "dashboard", List.of(), Actor.Role.VIEWER, NavigationAvailability.UNAVAILABLE);
        NavigationEntry wrongModule = new NavigationEntry("quality", "quality-placeholder", NavigationGroup.OPERATIONS, 1,
                "Quality", null, "dashboard", List.of(), Actor.Role.VIEWER, NavigationAvailability.UNAVAILABLE);
        NavigationEntry wrongLabel = new NavigationEntry("quality", "quality", NavigationGroup.OPERATIONS, 1,
                "Quality checks", null, "dashboard", List.of(), Actor.Role.VIEWER, NavigationAvailability.UNAVAILABLE);
        NavigationEntry wrongGroup = new NavigationEntry("quality", "quality", NavigationGroup.MANAGEMENT, 1,
                "Quality", null, "dashboard", List.of(), Actor.Role.VIEWER, NavigationAvailability.UNAVAILABLE);
        NavigationEntry linked = new NavigationEntry("quality", "quality", NavigationGroup.OPERATIONS, 1,
                "Quality", "/quality", "dashboard", List.of("/quality"), Actor.Role.VIEWER,
                NavigationAvailability.UNAVAILABLE);
        NavigationEntry routed = new NavigationEntry("quality", "quality", NavigationGroup.OPERATIONS, 1,
                "Quality", null, "dashboard", List.of("/quality"), Actor.Role.VIEWER,
                NavigationAvailability.UNAVAILABLE);

        assertFalse(registry.navigationEntries(new Actor("viewer", Actor.Role.VIEWER)).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> registry(otherModule));
        assertThrows(IllegalArgumentException.class, () -> registry(wrongId));
        assertThrows(IllegalArgumentException.class, () -> registry(wrongModule));
        assertThrows(IllegalArgumentException.class, () -> registry(wrongLabel));
        assertThrows(IllegalArgumentException.class, () -> registry(wrongGroup));
        assertThrows(IllegalArgumentException.class, () -> registry(linked));
        assertThrows(IllegalArgumentException.class, () -> registry(routed));
    }

    /** Keeps shell request collections immutable and independent of their inputs. */
    @Test
    void shellContextCopiesItsCollections() {
        LegalEntity entity = new LegalEntity(1, "KS", "Kitchen Sink", "EUR");
        LocalPersona persona = new LocalPersona("viewer", "Viewer", Actor.Role.VIEWER, true);
        NavigationEntry dashboard = entry("dashboard", "platform", NavigationGroup.OVERVIEW, 1,
                "/", List.of("/"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        List<LegalEntity> entities = new ArrayList<>(List.of(entity));
        List<LocalPersona> personas = new ArrayList<>(List.of(persona));
        List<NavigationEntry> navigation = new ArrayList<>(List.of(dashboard));

        ShellContext context = new ShellContext(new Actor("viewer", Actor.Role.VIEWER), persona, entity,
                entities, personas, 3, "platform", dashboard, navigation, null);
        entities.clear();
        personas.clear();
        navigation.clear();

        assertEquals(List.of(entity), context.entities());
        assertEquals(List.of(persona), context.personaChoices());
        assertEquals(List.of(dashboard), context.navigation());
        assertThrows(UnsupportedOperationException.class, () -> context.entities().clear());
    }

    private static NavigationRegistry registry(NavigationEntry... entries) {
        return new NavigationRegistry(List.of(() -> List.of(entries)));
    }

    private static NavigationEntry entry(String id, String moduleId, NavigationGroup group, int order,
                                         String href, List<String> routes, Actor.Role minimumRole,
                                         NavigationAvailability availability) {
        return new NavigationEntry(id, moduleId, group, order, id, href, "dashboard", routes, minimumRole,
                availability);
    }
}