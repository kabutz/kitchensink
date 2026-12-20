// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.kitchensink.erp.foundation.api.Actor;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Validates and resolves the complete set of module navigation contributions. */
public final class NavigationRegistry {
    private static final String ICON_SPRITE = "/static/kitchensink/icons/sprite.svg";
    private static final Pattern SYMBOL_ID = Pattern.compile("<symbol\\b[^>]*\\bid=\"([^\"]+)\"");
    private static final Comparator<NavigationEntry> ENTRY_ORDER = Comparator
            .comparing(NavigationEntry::group)
            .thenComparingInt(NavigationEntry::order)
            .thenComparing(NavigationEntry::id);
    private static final Set<String> ICON_KEYS = loadIconKeys();

    private final List<NavigationEntry> entries;

    /**
     * Collects and validates navigation contributions.
     * @param contributors module providers to combine
     * @throws IllegalArgumentException when a provider or entry violates the shell contract
     * @throws IllegalStateException when the bundled icon sprite is missing or unreadable
     */
    public NavigationRegistry(List<? extends ModuleNavigationContributor> contributors) {
        if (contributors == null) {
            throw new IllegalArgumentException("Navigation contributors are required.");
        }
        List<NavigationEntry> collected = new ArrayList<>();
        for (ModuleNavigationContributor contributor : contributors) {
            if (contributor == null) {
                throw new IllegalArgumentException("Navigation contributors must return entries.");
            }
            List<NavigationEntry> contribution = contributor.navigationEntries();
            if (contribution == null) {
                throw new IllegalArgumentException("Navigation contributors must return entries.");
            }
            collected.addAll(contribution);
        }
        validateEntries(collected);
        collected.sort(ENTRY_ORDER);
        entries = List.copyOf(collected);
    }

    /**
     * Returns entries permitted for the supplied local role in deterministic group/order sequence.
     * Viewer entries are visible to both roles; administrator entries are visible only to administrators.
     * @param actor current local actor
     * @return immutable visible navigation entries
     * @throws IllegalArgumentException if the actor or role is missing
     */
    public List<NavigationEntry> navigationEntries(Actor actor) {
        if (actor == null || actor.role() == null) {
            throw new IllegalArgumentException("A local actor is required to resolve navigation visibility.");
        }
        return entries.stream()
                .filter(entry -> entry.minimumRole() == Actor.Role.VIEWER || actor.role() == Actor.Role.ADMIN)
                .toList();
    }

    /**
     * Finds an entry by exact contributed page-route pattern; no path expansion or prefix matching is performed.
     * @param routePattern exact page-route pattern
     * @return the entry owning the pattern, or empty when no entry owns it
     */
    public Optional<NavigationEntry> entryForPageRoute(String routePattern) {
        if (routePattern == null) {
            return Optional.empty();
        }
        return entries.stream()
                .filter(entry -> entry.pageRoutePatterns().contains(routePattern))
                .findFirst();
    }

    private static void validateEntries(List<NavigationEntry> entries) {
        Set<String> ids = new HashSet<>();
        Map<String, String> routeOwners = new HashMap<>();
        for (NavigationEntry entry : entries) {
            validateEntry(entry);
            if (!ids.add(entry.id())) {
                throw new IllegalArgumentException("Duplicate navigation entry ID: " + entry.id());
            }
            for (String routePattern : entry.pageRoutePatterns()) {
                String previousOwner = routeOwners.putIfAbsent(routePattern, entry.id());
                if (previousOwner != null) {
                    throw new IllegalArgumentException("Route pattern " + routePattern
                            + " is owned by both " + previousOwner + " and " + entry.id() + ".");
                }
            }
        }
    }

    private static void validateEntry(NavigationEntry entry) {
        if (entry == null || blank(entry.id()) || blank(entry.moduleId()) || entry.group() == null || entry.order() < 0
                || blank(entry.label()) || entry.minimumRole() == null || entry.availability() == null) {
            throw new IllegalArgumentException("Navigation entries require an ID, module, group, label, role and availability.");
        }
        if (blank(entry.iconKey()) || !ICON_KEYS.contains(entry.iconKey())) {
            throw new IllegalArgumentException("Navigation entry " + entry.id() + " has no bundled icon.");
        }
        for (String routePattern : entry.pageRoutePatterns()) {
            if (!isRoutePattern(routePattern)) {
                throw new IllegalArgumentException("Navigation entry " + entry.id() + " has an invalid page route pattern.");
            }
        }
        if (entry.availability() == NavigationAvailability.AVAILABLE) {
            if (!isInternalLandingRoute(entry.href()) || entry.pageRoutePatterns().isEmpty()
                    || !entry.pageRoutePatterns().contains(entry.href())) {
                throw new IllegalArgumentException("Available navigation entry " + entry.id()
                        + " requires a concrete internal landing route declared among its page patterns.");
            }
        } else if (!entry.id().equals("quality") || !entry.moduleId().equals("quality")
                || !entry.label().equals("Quality")
                || entry.group() != NavigationGroup.OPERATIONS || entry.href() != null
                || !entry.pageRoutePatterns().isEmpty()) {
            throw new IllegalArgumentException("Only the Quality operations placeholder may be unavailable, without a link or page routes.");
        }
    }

    private static boolean isRoutePattern(String routePattern) {
        return !blank(routePattern) && routePattern.startsWith("/") && !routePattern.startsWith("//")
                && !routePattern.contains("//") && !routePattern.contains("?") && !routePattern.contains("#")
                && !routePattern.contains("\\") && routePattern.chars().noneMatch(Character::isWhitespace);
    }

    private static boolean isInternalLandingRoute(String href) {
        if (blank(href) || !href.startsWith("/") || href.startsWith("//")
                || href.contains("{") || href.contains("}")) {
            return false;
        }
        try {
            URI route = URI.create(href);
            return !route.isAbsolute() && route.getRawAuthority() == null && route.getRawQuery() == null
                    && route.getRawFragment() == null && route.getPath() != null && route.getPath().startsWith("/");
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static Set<String> loadIconKeys() {
        try (InputStream sprite = NavigationRegistry.class.getResourceAsStream(ICON_SPRITE)) {
            if (sprite == null) {
                throw new IllegalStateException("Bundled navigation icon sprite is missing: " + ICON_SPRITE);
            }
            String contents = new String(sprite.readAllBytes(), StandardCharsets.UTF_8);
            Matcher matcher = SYMBOL_ID.matcher(contents);
            Set<String> keys = new HashSet<>();
            while (matcher.find()) {
                keys.add(matcher.group(1));
            }
            if (keys.isEmpty()) {
                throw new IllegalStateException("Bundled navigation icon sprite has no symbols: " + ICON_SPRITE);
            }
            return Set.copyOf(keys);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read bundled navigation icon sprite: " + ICON_SPRITE, ex);
        }
    }
}