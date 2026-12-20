// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.kitchensink.erp.foundation.api.Actor;

import java.util.List;

/**
 * Immutable, actor-scoped data needed to render the shared application shell.
 * @param actor resolved local actor for this request
 * @param currentPersona selected local persona
 * @param selectedEntity selected, actor-accessible entity
 * @param entities entities available to the actor
 * @param personaChoices personas available to the local switcher
 * @param unreadCount exact unread notification total for the actor and entity
 * @param currentModule module of the active entry, or null when no route matches
 * @param activeEntry matched navigation entry, or null when no route matches
 * @param navigation entries visible to the actor
 * @param selectionNotice notice shown after recovering a stale selection, or null
 */
public record ShellContext(
        Actor actor,
        LocalPersona currentPersona,
        LegalEntity selectedEntity,
        List<LegalEntity> entities,
        List<LocalPersona> personaChoices,
        long unreadCount,
        String currentModule,
        NavigationEntry activeEntry,
        List<NavigationEntry> navigation,
        String selectionNotice) {

    /**
     * Copies the lists so request state cannot be changed through their original collections.
     * @param actor resolved local actor for this request
     * @param currentPersona selected local persona
     * @param selectedEntity selected, actor-accessible entity
     * @param entities entities available to the actor
     * @param personaChoices personas available to the local switcher
     * @param unreadCount exact unread notification total for the actor and entity
     * @param currentModule module of the active entry, or null when no route matches
     * @param activeEntry matched navigation entry, or null when no route matches
     * @param navigation entries visible to the actor
     * @param selectionNotice notice shown after recovering a stale selection, or null
     */
    public ShellContext {
        entities = List.copyOf(entities);
        personaChoices = List.copyOf(personaChoices);
        navigation = List.copyOf(navigation);
    }
}