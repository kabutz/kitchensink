// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class WorkOrderLifecycleTest {
    private final WorkOrderLifecycle lifecycle = new WorkOrderLifecycle();

    @Test
    void allowsOnlyTheDocumentedDraftReleaseStartCompleteAndCancelTransitions() {
        assertEquals(WorkOrderState.RELEASED, lifecycle.transition(WorkOrderState.DRAFT, WorkOrderCommand.RELEASE));
        assertEquals(WorkOrderState.CANCELLED, lifecycle.transition(WorkOrderState.DRAFT, WorkOrderCommand.CANCEL));
        assertEquals(WorkOrderState.IN_PROGRESS, lifecycle.transition(WorkOrderState.RELEASED, WorkOrderCommand.START));
        assertEquals(WorkOrderState.CANCELLED, lifecycle.transition(WorkOrderState.RELEASED, WorkOrderCommand.CANCEL));
        assertEquals(WorkOrderState.COMPLETED,
                lifecycle.transition(WorkOrderState.IN_PROGRESS, WorkOrderCommand.COMPLETE));
    }

    @Test
    void rejectsSkippedStepsRepeatedCompletionAndTransitionsFromTerminalStates() {
        assertThrows(IllegalStateException.class,
                () -> lifecycle.transition(WorkOrderState.DRAFT, WorkOrderCommand.START));
        assertThrows(IllegalStateException.class,
                () -> lifecycle.transition(WorkOrderState.DRAFT, WorkOrderCommand.COMPLETE));
        assertThrows(IllegalStateException.class,
                () -> lifecycle.transition(WorkOrderState.RELEASED, WorkOrderCommand.RELEASE));
        assertThrows(IllegalStateException.class,
                () -> lifecycle.transition(WorkOrderState.RELEASED, WorkOrderCommand.COMPLETE));
        assertThrows(IllegalStateException.class,
                () -> lifecycle.transition(WorkOrderState.IN_PROGRESS, WorkOrderCommand.RELEASE));
        assertThrows(IllegalStateException.class,
                () -> lifecycle.transition(WorkOrderState.IN_PROGRESS, WorkOrderCommand.START));
        assertThrows(IllegalStateException.class,
                () -> lifecycle.transition(WorkOrderState.IN_PROGRESS, WorkOrderCommand.CANCEL));
        for (WorkOrderState terminal : new WorkOrderState[]{WorkOrderState.COMPLETED, WorkOrderState.CANCELLED}) {
            for (WorkOrderCommand command : WorkOrderCommand.values()) {
                assertThrows(IllegalStateException.class, () -> lifecycle.transition(terminal, command));
            }
        }
    }

    @Test
    void requiresAnExplicitCurrentStateAndCommand() {
        assertThrows(NullPointerException.class, () -> lifecycle.transition(null, WorkOrderCommand.RELEASE));
        assertThrows(NullPointerException.class, () -> lifecycle.transition(WorkOrderState.DRAFT, null));
    }
}