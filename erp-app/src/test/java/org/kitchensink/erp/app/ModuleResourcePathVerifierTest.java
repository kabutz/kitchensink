// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks deterministic module-resource JAR fixtures for duplicate namespaced paths. */
class ModuleResourcePathVerifierTest {
    @TempDir
    Path temporary;

    /** Distinct module namespaces and the shared root license do not collide. */
    @Test
    void acceptsDistinctModuleResourcesAndSharedLicense() throws IOException {
        String catalogResource = "META-INF/kitchensink/catalog/db/migration/V03001.sql";
        String salesResource = "META-INF/kitchensink/sales/db/migration/V09001.sql";
        Path catalog = jar("erp-catalog.jar", catalogResource, "META-INF/kitchensink/LICENSE");
        Path sales = jar("erp-sales.jar", salesResource, "META-INF/kitchensink/LICENSE");

        Map<String, List<String>> owners = ModuleResourcePathVerifier.resourceOwners(List.of(catalog, sales));
        assertTrue(owners.containsKey(catalogResource));
        assertTrue(owners.containsKey(salesResource));
        assertFalse(owners.containsKey("META-INF/kitchensink/LICENSE"));
        assertTrue(ModuleResourcePathVerifier.duplicatePaths(List.of(catalog, sales)).isEmpty());
    }

    /** A resource copied under the same module path in two JARs is reported with both owners. */
    @Test
    void reportsDuplicateModuleResourcePathAcrossJars() throws IOException {
        String resource = "META-INF/kitchensink/catalog/db/migration/V03001.sql";
        Path first = jar("erp-catalog.jar", resource);
        Path second = jar("erp-app.jar", resource);

        assertEquals(Map.of(resource, List.of("erp-app.jar", "erp-catalog.jar")),
                ModuleResourcePathVerifier.duplicatePaths(List.of(first, second)));
    }

    /** Creates one deterministic JAR containing the supplied resource paths. */
    private Path jar(String fileName, String... resources) throws IOException {
        Path jar = temporary.resolve(fileName);
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
            for (String resource : resources) {
                output.putNextEntry(new JarEntry(resource));
                output.write(resource.getBytes(StandardCharsets.UTF_8));
                output.closeEntry();
            }
        }
        return jar;
    }
}

/** Finds collisions in module-owned `META-INF/kitchensink/` resources in first-party JARs. */
final class ModuleResourcePathVerifier {
    private static final String RESOURCE_ROOT = "META-INF/kitchensink/";
    private static final String SHARED_LICENSE = RESOURCE_ROOT + "LICENSE";

    private ModuleResourcePathVerifier() {
    }

    /**
     * Finds namespaced resource paths occurring more than once across the given module JARs.
     * The common root license and standard JAR metadata are not module-owned resource paths.
     *
     * @param moduleJars first-party module JARs to inspect
     * @return duplicate resource paths mapped to their owning JAR file names
     * @throws IOException if a JAR cannot be read
     */
    static Map<String, List<String>> duplicatePaths(List<Path> moduleJars) throws IOException {
        Map<String, List<String>> owners = resourceOwners(moduleJars);
        Map<String, List<String>> duplicates = new TreeMap<>();
        owners.forEach((resource, jars) -> {
            if (jars.size() > 1) {
                duplicates.put(resource, List.copyOf(jars));
            }
        });
        return duplicates;
    }

    /** Returns each module-owned resource path and the JARs that contain it. */
    static Map<String, List<String>> resourceOwners(List<Path> moduleJars) throws IOException {
        Map<String, List<String>> owners = new TreeMap<>();
        for (Path moduleJar : moduleJars.stream().sorted().toList()) {
            try (JarFile jar = new JarFile(moduleJar.toFile())) {
                var entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    String resource = entry.getName();
                    if (entry.isDirectory() || !resource.startsWith(RESOURCE_ROOT)
                            || SHARED_LICENSE.equals(resource)) {
                        continue;
                    }
                    owners.computeIfAbsent(resource, ignored -> new ArrayList<>())
                            .add(moduleJar.getFileName().toString());
                }
            }
        }
        Map<String, List<String>> immutableOwners = new TreeMap<>();
        owners.forEach((resource, jars) -> immutableOwners.put(resource, List.copyOf(jars)));
        return immutableOwners;
    }
}