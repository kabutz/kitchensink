// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Platform's V01026 migration on fresh and populated file databases. */
class PlatformFlywayRegistrationTest {
    private static final String PLATFORM_LOCATION = "classpath:META-INF/kitchensink/db/migration";
    private static final String PLATFORM_MIGRATION_RESOURCE_PATH = "META-INF/kitchensink/db/migration/";
    private static final String FISCAL_YEAR_SCRIPT = "V01026__platform_fiscal_years.sql";
    private static final String PREVIOUS_PLATFORM_SCRIPT = "V01025__job_failure_reference.sql";

    @TempDir
    Path temporary;

    /** Fresh installs and pre-V01026 databases with later module migrations apply the same Platform schema. */
    @Test
    void fiscalYearMigrationRegistersForFreshAndUpgradedDatabases() throws Exception {
        FlywaySettings settings = canonicalSettings();
        assertTrue(settings.outOfOrder(), "Canonical Flyway out-of-order policy is not enabled");
        assertTrue(settings.validateOnMigrate(), "Canonical Flyway validation is not enabled");
        assertTrue(settings.locations().contains(PLATFORM_LOCATION), "Canonical Flyway locations omit Platform");

        Path freshDatabase = temporary.resolve("fresh/kitchensink");
        Files.createDirectories(freshDatabase.getParent());
        Flyway freshFlyway = flyway(freshDatabase, settings.locations(), settings);
        freshFlyway.migrate();
        MigrationInfo freshFiscalYear = migration(freshFlyway, FISCAL_YEAR_SCRIPT);
        assertEquals(MigrationState.SUCCESS, freshFiscalYear.getState());
        assertFiscalYearTableExists(freshDatabase);

        Path baselineDatabase = temporary.resolve("pre-v01026/kitchensink");
        Files.createDirectories(baselineDatabase.getParent());
        Path priorPlatformLocation = copyPlatformMigrationsWithoutFiscalYears(
                temporary.resolve("prior-platform-migrations"), PlatformFlywayRegistrationTest.class.getClassLoader());
        List<String> baselineLocations = settings.locations().stream()
                .map(location -> PLATFORM_LOCATION.equals(location)
                        ? "filesystem:" + priorPlatformLocation.toAbsolutePath().normalize() : location)
                .toList();
        Flyway baselineFlyway = flyway(baselineDatabase, baselineLocations, settings);
        baselineFlyway.migrate();
        assertEquals(MigrationState.SUCCESS, migration(baselineFlyway, PREVIOUS_PLATFORM_SCRIPT).getState());
        assertTrue(Arrays.stream(baselineFlyway.info().applied()).anyMatch(applied -> applied.getVersion() != null
                        && applied.getVersion().getVersion().equals("25001")),
                "Upgrade baseline must include Demo Data V25001");
        assertTrue(Arrays.stream(baselineFlyway.info().applied())
                        .noneMatch(applied -> FISCAL_YEAR_SCRIPT.equals(applied.getScript())),
                "Prior Platform migrations unexpectedly include V01026");

        Flyway upgradedFlyway = flyway(baselineDatabase, settings.locations(), settings);
        upgradedFlyway.migrate();
        upgradedFlyway.validate();
        MigrationInfo upgradedFiscalYear = migration(upgradedFlyway, FISCAL_YEAR_SCRIPT);
        assertEquals(MigrationState.OUT_OF_ORDER, upgradedFiscalYear.getState());
        assertEquals(freshFiscalYear.getChecksum(), upgradedFiscalYear.getChecksum());
        assertFiscalYearTableExists(baselineDatabase);

        Flyway restartedFlyway = flyway(baselineDatabase, settings.locations(), settings);
        restartedFlyway.validate();
        assertEquals(MigrationState.OUT_OF_ORDER, migration(restartedFlyway, FISCAL_YEAR_SCRIPT).getState());
    }

    /** Copies the same real Platform scripts when the source classpath uses directories or JARs. */
    @Test
    void migrationCopySupportsExplodedAndJarResources() throws Exception {
        Path sourceRoot = temporary.resolve("platform-resource-fixture");
        Path sourceDirectory = copyPlatformMigrationsWithoutFiscalYears(
                sourceRoot.resolve(PLATFORM_MIGRATION_RESOURCE_PATH),
                PlatformFlywayRegistrationTest.class.getClassLoader());
        try (InputStream fiscalYear = PlatformFlywayRegistrationTest.class.getClassLoader()
                .getResourceAsStream(PLATFORM_MIGRATION_RESOURCE_PATH + FISCAL_YEAR_SCRIPT)) {
            assertNotNull(fiscalYear, "The Platform fiscal-year migration resource is missing: " + FISCAL_YEAR_SCRIPT);
            Files.copy(fiscalYear, sourceDirectory.resolve(FISCAL_YEAR_SCRIPT));
        }

        Path explodedCopy;
        try (URLClassLoader explodedClassLoader = new URLClassLoader(
                new URL[]{sourceRoot.toUri().toURL()}, null)) {
            explodedCopy = copyPlatformMigrationsWithoutFiscalYears(
                    temporary.resolve("exploded-copy"), explodedClassLoader);
        }
        assertCopiedPlatformMigrations(explodedCopy);

        Path migrationJar = jarPlatformScripts(sourceDirectory, temporary.resolve("platform-migrations.jar"));
        try (URLClassLoader jarClassLoader = new URLClassLoader(new URL[]{migrationJar.toUri().toURL()}, null)) {
            Path jarCopy = copyPlatformMigrationsWithoutFiscalYears(temporary.resolve("jar-copy"), jarClassLoader);
            assertCopiedPlatformMigrations(jarCopy);
        }
    }

    /** Reports the missing prior migration rather than failing later while resolving its parent directory. */
    @Test
    void missingPriorMigrationFailsClearly() throws Exception {
        try (URLClassLoader emptyClassLoader = new URLClassLoader(new URL[0], null)) {
            AssertionError error = assertThrows(AssertionError.class,
                    () -> copyPlatformMigrationsWithoutFiscalYears(temporary.resolve("missing-copy"), emptyClassLoader));
            assertTrue(error.getMessage().contains(PREVIOUS_PLATFORM_SCRIPT));
        }
    }

    /** Reads the canonical application Flyway settings used by packaged startup. */
    private static FlywaySettings canonicalSettings() throws Exception {
        Properties properties = new Properties();
        try (InputStream input = PlatformFlywayRegistrationTest.class.getResourceAsStream("/application.properties")) {
            assertNotNull(input, "Canonical application.properties is missing");
            properties.load(input);
        }
        List<String> locations = Arrays.stream(properties.getProperty("spring.flyway.locations", "").split(","))
                .map(String::trim)
                .toList();
        return new FlywaySettings(locations,
                Boolean.parseBoolean(properties.getProperty("spring.flyway.out-of-order")),
                Boolean.parseBoolean(properties.getProperty("spring.flyway.validate-on-migrate")));
    }

    /** Runs Flyway with the canonical database policy and the supplied resource locations. */
    private static Flyway flyway(Path database, List<String> locations, FlywaySettings settings) {
        return Flyway.configure()
                .dataSource(databaseUrl(database), "sa", "")
                .locations(locations.toArray(String[]::new))
                .outOfOrder(settings.outOfOrder())
                .validateOnMigrate(settings.validateOnMigrate())
                .load();
    }

    /** Finds one applied migration by its exact script name. */
    private static MigrationInfo migration(Flyway flyway, String script) {
        return Arrays.stream(flyway.info().applied())
                .filter(applied -> script.equals(applied.getScript()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Migration was not applied: " + script));
    }

    /** Copies the Platform migration directory as it existed before V01026. */
    private static Path copyPlatformMigrationsWithoutFiscalYears(Path destination, ClassLoader classLoader)
            throws Exception {
        URL previousMigration = classLoader.getResource(PLATFORM_MIGRATION_RESOURCE_PATH + PREVIOUS_PLATFORM_SCRIPT);
        assertNotNull(previousMigration, "The prior Platform migration resource is missing: "
                + PREVIOUS_PLATFORM_SCRIPT);
        Files.createDirectories(destination);
        String resourcePrefix = PLATFORM_MIGRATION_RESOURCE_PATH;
        if ("file".equals(previousMigration.getProtocol())) {
            Path sourceDirectory = Path.of(previousMigration.toURI()).getParent();
            try (var files = Files.list(sourceDirectory)) {
                for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".sql")).toList()) {
                    if (!FISCAL_YEAR_SCRIPT.equals(file.getFileName().toString())) {
                        Files.copy(file, destination.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            return destination;
        }
        if ("jar".equals(previousMigration.getProtocol())) {
            JarURLConnection connection = (JarURLConnection) previousMigration.openConnection();
            connection.setUseCaches(false);
            try (JarFile jar = new JarFile(Path.of(connection.getJarFileURL().toURI()).toFile())) {
                var entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (entry.isDirectory() || !name.startsWith(resourcePrefix)) {
                        continue;
                    }
                    String fileName = name.substring(resourcePrefix.length());
                    if (fileName.contains("/") || !fileName.endsWith(".sql")
                            || FISCAL_YEAR_SCRIPT.equals(fileName)) {
                        continue;
                    }
                    try (InputStream input = jar.getInputStream(entry)) {
                        Files.copy(input, destination.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            return destination;
        }
        throw new IllegalStateException("Unsupported Platform migration resource URL: " + previousMigration);
    }

    /** Packages the fixture migration scripts under their classpath resource names. */
    private static Path jarPlatformScripts(Path sourceDirectory, Path jarPath) throws Exception {
        try (var files = Files.list(sourceDirectory);
             JarOutputStream jar = new JarOutputStream(Files.newOutputStream(jarPath))) {
            for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".sql")).toList()) {
                jar.putNextEntry(new JarEntry(PLATFORM_MIGRATION_RESOURCE_PATH + file.getFileName()));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        return jarPath;
    }

    /** Verifies the real V01025 fixture is copied and V01026 is omitted from the earlier baseline. */
    private static void assertCopiedPlatformMigrations(Path copiedDirectory) {
        assertTrue(Files.isRegularFile(copiedDirectory.resolve(PREVIOUS_PLATFORM_SCRIPT)));
        assertFalse(Files.exists(copiedDirectory.resolve(FISCAL_YEAR_SCRIPT)));
    }

    /** Confirms V01026 created its table in the target database. */
    private static void assertFiscalYearTableExists(Path database) throws Exception {
        try (Connection connection = DriverManager.getConnection(databaseUrl(database), "sa", "");
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                     + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'FISCAL_YEAR'")) {
            result.next();
            assertEquals(1, result.getInt(1));
        }
    }

    /** Returns the H2 file URL used by this test's disposable databases. */
    private static String databaseUrl(Path database) {
        return "jdbc:h2:file:" + database.toAbsolutePath().normalize();
    }

    private record FlywaySettings(List<String> locations, boolean outOfOrder, boolean validateOnMigrate) {
    }
}