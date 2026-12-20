// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import java.util.List;
import jakarta.servlet.http.HttpSession;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.manufacturing.web.BomRevisionController;
import org.kitchensink.erp.manufacturing.web.ManufacturingController;
import org.kitchensink.erp.manufacturing.web.SchedulingController;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.ShellContext;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Test composition using the actual manufacturing, catalog and platform module configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CatalogConfiguration.class, ManufacturingConfiguration.class,
        ManufacturingController.class, BomRevisionController.class, SchedulingController.class,
        ManufacturingTestShellContextAdvice.class})
public class ManufacturingTestApplication {
    /** Creates the integration-test application configuration. */
    public ManufacturingTestApplication() {}
}

/** Supplies shell state when module-only MVC tests render the shared page layout. */
@ControllerAdvice
class ManufacturingTestShellContextAdvice {
    private static final NavigationEntry MANUFACTURING_ENTRY = new NavigationEntry("manufacturing",
            "manufacturing", NavigationGroup.OPERATIONS, 1, "Manufacturing", "/manufacturing/work-orders",
            "manufacturing", List.of("/manufacturing/work-orders", "/manufacturing/work-orders/{workOrderId}",
                    "/manufacturing/boms", "/manufacturing/boms/explosion", "/manufacturing/schedule"),
            Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);

    /** Returns a route shell fixture matching the selected local persona and entity.
     * @param session request session used by the module's controller fixture
     * @return shell data for rendering the shared page layout
     */
    @ModelAttribute("shell")
    ShellContext shellContext(HttpSession session) {
        Object personaAttribute = session.getAttribute("persona");
        String personaId = personaAttribute instanceof String value ? value : "viewer";
        Actor.Role role = "admin".equals(personaId) ? Actor.Role.ADMIN : Actor.Role.VIEWER;
        Actor actor = new Actor(personaId, role);
        LocalPersona persona = new LocalPersona(personaId,
                role == Actor.Role.ADMIN ? "Administrator" : "Viewer", role, true);
        Object entityAttribute = session.getAttribute("entityId");
        long entityId = entityAttribute instanceof Number number ? number.longValue() : 1L;
        LegalEntity entity = new LegalEntity(entityId, "ENTITY-" + entityId, "Entity " + entityId, "EUR");
        return new ShellContext(actor, persona, entity, List.of(entity), List.of(persona), 0, "manufacturing",
                MANUFACTURING_ENTRY, List.of(MANUFACTURING_ENTRY), null);
    }
}
