// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

/** Project amendment approval states. */
public enum ProjectChangeRequestStatus {
    /** Request is awaiting an administrator decision. */
    SUBMITTED,
    /** Requested budget and/or schedule changes were applied. */
    APPROVED,
    /** Request was declined without changing current project values. */
    REJECTED
}