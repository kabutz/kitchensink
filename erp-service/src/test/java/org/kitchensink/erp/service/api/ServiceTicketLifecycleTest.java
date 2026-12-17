// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** Verifies every ticket transition and rejected command boundary. */
class ServiceTicketLifecycleTest {
    private final ServiceTicketLifecycle lifecycle = new ServiceTicketLifecycle();

    /** SRV-TICKET-STATE-01: documents the complete supported state graph. */
    @Test
    void transitionsOnlyAlongThePublishedTicketGraph() {
        assertEquals(ServiceTicketState.IN_PROGRESS,
                lifecycle.transition(ServiceTicketState.OPEN, ServiceTicketCommand.START_WORK));
        assertEquals(ServiceTicketState.CANCELLED,
                lifecycle.transition(ServiceTicketState.OPEN, ServiceTicketCommand.CANCEL));
        assertEquals(ServiceTicketState.WAITING_FOR_PARTS,
                lifecycle.transition(ServiceTicketState.IN_PROGRESS, ServiceTicketCommand.WAIT_FOR_PARTS));
        assertEquals(ServiceTicketState.IN_PROGRESS,
                lifecycle.transition(ServiceTicketState.WAITING_FOR_PARTS, ServiceTicketCommand.RESUME_WORK));
        assertEquals(ServiceTicketState.COMPLETED_NO_PARTS,
                lifecycle.transition(ServiceTicketState.IN_PROGRESS, ServiceTicketCommand.COMPLETE_NO_PARTS));
        assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS,
                lifecycle.transition(ServiceTicketState.IN_PROGRESS, ServiceTicketCommand.COMPLETE_WITH_PARTS));
        assertEquals(ServiceTicketState.OPEN,
                lifecycle.transition(ServiceTicketState.COMPLETED_NO_PARTS, ServiceTicketCommand.REOPEN));
    }

    /** SRV-TICKET-STATE-02: rejects duplicate completion and terminal/invalid transitions. */
    @Test
    void rejectsCommandsOutsideTheirAllowedStates() {
        Map<Transition, ServiceTicketState> allowed = Map.of(
                new Transition(ServiceTicketState.OPEN, ServiceTicketCommand.START_WORK), ServiceTicketState.IN_PROGRESS,
                new Transition(ServiceTicketState.OPEN, ServiceTicketCommand.CANCEL), ServiceTicketState.CANCELLED,
                new Transition(ServiceTicketState.IN_PROGRESS, ServiceTicketCommand.WAIT_FOR_PARTS),
                ServiceTicketState.WAITING_FOR_PARTS,
                new Transition(ServiceTicketState.IN_PROGRESS, ServiceTicketCommand.COMPLETE_NO_PARTS),
                ServiceTicketState.COMPLETED_NO_PARTS,
                new Transition(ServiceTicketState.IN_PROGRESS, ServiceTicketCommand.COMPLETE_WITH_PARTS),
                ServiceTicketState.COMPLETED_WITH_PARTS,
                new Transition(ServiceTicketState.WAITING_FOR_PARTS, ServiceTicketCommand.RESUME_WORK),
                ServiceTicketState.IN_PROGRESS,
                new Transition(ServiceTicketState.COMPLETED_NO_PARTS, ServiceTicketCommand.REOPEN),
                ServiceTicketState.OPEN);
        for (ServiceTicketState state : ServiceTicketState.values()) {
            for (ServiceTicketCommand command : ServiceTicketCommand.values()) {
                ServiceTicketState result = allowed.get(new Transition(state, command));
                if (result == null) {
                    assertThrows(IllegalArgumentException.class, () -> lifecycle.transition(state, command));
                } else {
                    assertEquals(result, lifecycle.transition(state, command));
                }
            }
        }
    }

    private record Transition(ServiceTicketState state, ServiceTicketCommand command) {}
}