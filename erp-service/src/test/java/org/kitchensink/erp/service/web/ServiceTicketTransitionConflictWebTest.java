// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketTransitionConflictException;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** The ticket transition route reports a guard conflict as a visible error, not a server error. */
class ServiceTicketTransitionConflictWebTest {
    @Test
    void transitionConflictRedirectsWithUserVisibleError() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        ServiceTicketService tickets = mock(ServiceTicketService.class);
        PlatformService platform = mock(PlatformService.class);
        when(platform.localActor("admin")).thenReturn(admin);
        String message = "Service ticket SRV-7 has an active appointment; cancel the appointment before applying CANCEL.";
        when(tickets.transition(eq(admin), eq(1L), eq(7L), any(ServiceTicketTransitionRequest.class)))
                .thenThrow(new ServiceTicketTransitionConflictException(message));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ServiceTicketController(tickets,
                mock(CatalogService.class), platform, Clock.systemUTC())).build();

        mvc.perform(post("/service/tickets/7/transition")
                        .sessionAttr("persona", "admin").sessionAttr("entityId", 1L)
                        .param("requestKey", "cancel-7").param("command", "CANCEL")
                        .param("detail", "Customer withdrew"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/service/tickets/7"))
                .andExpect(flash().attribute("error", message));
    }
}
