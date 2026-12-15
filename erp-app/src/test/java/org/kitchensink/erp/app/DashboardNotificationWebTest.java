// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exercises empty and populated dashboard notification rendering through MVC. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:dashboard_notification_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class DashboardNotificationWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired
    MockMvc mockMvc;

    @Autowired
    PlatformService platform;

    @Test
    void dashboardRendersOnlyTheRelevantNotificationState() throws Exception {
        String personaId = "ui-notice-" + UUID.randomUUID().toString().substring(0, 8);
        platform.createLocalPersona(ADMIN, personaId, "Notification test", Actor.Role.VIEWER);
        String otherEntityCode = "KS-UI-" + personaId.substring("ui-notice-".length()).toUpperCase(Locale.ROOT);
        platform.createLegalEntity(ADMIN, otherEntityCode, "Notification test entity", "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        platform.setPersonaEntityAccess(ADMIN, otherEntityId, personaId, true);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", personaId);

        String emptyDashboard = dashboard(session);
        assertTrue(emptyDashboard.contains("No notifications yet"));

        String message = "Dashboard notification " + personaId;
        platform.sendNotification(ADMIN, 1, personaId, message);
        String otherEntityMessage = "Other entity notification " + personaId;
        platform.sendNotification(ADMIN, otherEntityId, personaId, otherEntityMessage);
        String populatedDashboard = dashboard(session);
        assertTrue(populatedDashboard.contains(message));
        assertFalse(populatedDashboard.contains(otherEntityMessage));
        assertFalse(populatedDashboard.contains("No notifications yet"));

        String defaultViewerDashboard = dashboard(new MockHttpSession());
        assertFalse(defaultViewerDashboard.contains(message));
    }

    private String dashboard(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/dashboard").session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }
}