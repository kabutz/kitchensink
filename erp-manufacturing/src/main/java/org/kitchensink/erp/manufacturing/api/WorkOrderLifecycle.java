// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;

/** Pure state-transition rules for the descriptive lifecycle of a production work order. */
public final class WorkOrderLifecycle {
    /** Creates a stateless work-order transition evaluator. */
    public WorkOrderLifecycle() {
    }

    /**
     * Evaluates one requested work-order state transition without performing production effects.
     *
     * <p>Allowed transitions are DRAFT to RELEASED or CANCELLED, RELEASED to IN_PROGRESS or CANCELLED,
     * and IN_PROGRESS to COMPLETED. COMPLETED and CANCELLED are terminal. Repeated completion is rejected.
     * The method does not reserve/issue components, record WIP or receive finished goods.</p>
     *
     * @param current current descriptive work-order state
     * @param command requested transition command
     * @return the resulting descriptive state
     * @throws IllegalStateException if the command is not allowed from the current state
     * @throws NullPointerException if a required value is null
     */
    public WorkOrderState transition(WorkOrderState current, WorkOrderCommand command) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(command, "command");
        return switch (current) {
            case DRAFT -> switch (command) {
                case RELEASE -> WorkOrderState.RELEASED;
                case CANCEL -> WorkOrderState.CANCELLED;
                default -> throw invalidTransition(current, command);
            };
            case RELEASED -> switch (command) {
                case START -> WorkOrderState.IN_PROGRESS;
                case CANCEL -> WorkOrderState.CANCELLED;
                default -> throw invalidTransition(current, command);
            };
            case IN_PROGRESS -> switch (command) {
                case COMPLETE -> WorkOrderState.COMPLETED;
                default -> throw invalidTransition(current, command);
            };
            case COMPLETED, CANCELLED -> throw invalidTransition(current, command);
        };
    }

    private IllegalStateException invalidTransition(WorkOrderState current, WorkOrderCommand command) {
        return new IllegalStateException("Cannot " + command + " a work order in state " + current);
    }
}