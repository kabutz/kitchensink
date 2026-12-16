// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks namespaced resources in the actual first-party JARs assembled for the application distribution. */
class ModuleResourceCollisionIT {
    /** Packaged module JARs must not publish the same module-owned resource path. */
    @Test
    void firstPartyDistributionJarsHaveNoDuplicateModuleResources() throws IOException {
        String libraryDirectory = System.getProperty("erp.app.distribution.lib");
        assertNotNull(libraryDirectory, "Failsafe must provide the packaged distribution library directory");
        Path library = Path.of(libraryDirectory);
        assertTrue(Files.isDirectory(library), "Packaged application library directory is missing: " + library);

        List<Path> moduleJars;
        try (Stream<Path> files = Files.list(library)) {
            moduleJars = files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().startsWith("erp-"))
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .sorted()
                    .toList();
        }
        assertTrue(moduleJars.stream().anyMatch(path -> path.getFileName().toString().startsWith("erp-app-")),
                "Packaged application JAR is missing");
        assertTrue(moduleJars.stream().anyMatch(path -> path.getFileName().toString().startsWith("erp-platform-")),
                "Packaged Platform module JAR is missing");
        assertTrue(moduleJars.size() > 1, "Packaged first-party module JARs are missing");

        Map<String, List<String>> resources = ModuleResourcePathVerifier.resourceOwners(moduleJars);
        assertFalse(resources.isEmpty(), "No module-owned META-INF/kitchensink resources found in packaged JARs");
        Map<String, List<String>> duplicates = ModuleResourcePathVerifier.duplicatePaths(moduleJars);
        assertTrue(duplicates.isEmpty(), () -> "Duplicate module resource paths in packaged JARs: " + duplicates);
    }
}