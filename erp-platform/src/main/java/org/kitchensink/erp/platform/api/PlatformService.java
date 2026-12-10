// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.kitchensink.erp.foundation.api.Actor;
import java.util.List;

/** Operations on the local fictional organization. */
public interface PlatformService {
    /**
     * Reads the organization name.
     * @return the current name
     */
    String organizationName();

    /**
     * Changes the organization name and appends an audit record atomically.
     * @param actor selected demo actor, required to be an administrator
     * @param name nonblank name of at most 200 characters
     * @throws IllegalArgumentException when the name is invalid
     * @throws SecurityException when the actor is not an administrator
     */
    void rename(Actor actor, String name);

    /**
     * Reads the audit trail.
     * @param actor selected demo administrator
     * @return newest entries first
     * @throws SecurityException when the actor is not an administrator
     */
    List<AuditEntry> audit(Actor actor);
}
