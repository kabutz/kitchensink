// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

/** Planned lifecycle of project work; completion is terminal in this slice. */
public enum ProjectTaskStatus {
    /** Work is defined but has not started. */
    PLANNED,
    /** Work is currently under way. */
    IN_PROGRESS,
    /** Work is complete and terminal in this slice. */
    COMPLETE
}