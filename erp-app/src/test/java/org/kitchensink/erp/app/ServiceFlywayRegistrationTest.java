// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Service's late-arriving migrations on fresh and licensed-baseline file databases. */
class ServiceFlywayRegistrationTest {
    private static final String SERVICE_LOCATION = "classpath:META-INF/kitchensink/service/db/migration";
    private static final Set<String> SERVICE_VERSIONS =
            Set.of("16001", "16002", "16003", "16004", "16005", "16006", "16007", "16008", "16009",
                    "16010", "16011");
    private static final Pattern SERVICE_VERSION_RANGE = Pattern.compile("16\\d{3}");

    @TempDir
    Path temporary;

    /** Fresh installs and licensed-baseline upgrades apply the same immutable Service schema. */
    @Test
    void freshAndLicensedUpgradeApplyEquivalentServiceSchema() throws Exception {
        FlywaySettings settings = canonicalSettings();
        assertTrue(settings.outOfOrder(), "Canonical Flyway out-of-order policy is not enabled");
        assertTrue(settings.validateOnMigrate(), "Canonical Flyway validation is not enabled");
        assertTrue(settings.locations().contains(SERVICE_LOCATION), "Canonical Flyway locations omit Service");
        List<String> licensedBaselineLocations = settings.locations().stream()
                .filter(location -> !SERVICE_LOCATION.equals(location))
                .toList();

        Path freshDatabase = temporary.resolve("fresh/kitchensink");
        Files.createDirectories(freshDatabase.getParent());
        Flyway freshFlyway = flyway(freshDatabase, settings.locations(), settings);
        freshFlyway.migrate();
        Map<String, MigrationInfo> freshMigrations = serviceMigrations(freshFlyway);
        assertEquals(SERVICE_VERSIONS, freshMigrations.keySet());
        assertTrue(freshMigrations.values().stream()
                .allMatch(migration -> migration.getState() == MigrationState.SUCCESS));
        List<Integer> freshInstalledRanks = freshMigrations.values().stream()
                .map(MigrationInfo::getInstalledRank)
                .toList();
        assertEquals(freshInstalledRanks.stream().sorted().toList(), freshInstalledRanks,
                "Fresh Service migrations were not installed in version order");

        Path upgradeDatabase = temporary.resolve("licensed-baseline/kitchensink");
        Files.createDirectories(upgradeDatabase.getParent());
        Flyway baselineFlyway = flyway(upgradeDatabase, licensedBaselineLocations, settings);
        baselineFlyway.migrate();
        assertTrue(Arrays.stream(baselineFlyway.info().applied())
                .anyMatch(migration -> migration.getVersion() != null
                        && migration.getVersion().getVersion().equals("25001")),
                "Licensed pre-registration baseline must already contain Demo Data V25001");
        assertTrue(serviceMigrations(baselineFlyway).isEmpty());

        Flyway upgradeFlyway = flyway(upgradeDatabase, settings.locations(), settings);
        upgradeFlyway.migrate();
        Map<String, MigrationInfo> upgradedMigrations = serviceMigrations(upgradeFlyway);
        assertEquals(SERVICE_VERSIONS, upgradedMigrations.keySet());
        assertTrue(upgradedMigrations.values().stream()
                .allMatch(migration -> migration.getState() == MigrationState.OUT_OF_ORDER));
        assertEquals(checksums(freshMigrations), checksums(upgradedMigrations));

        Flyway restartedFlyway = flyway(upgradeDatabase, settings.locations(), settings);
        restartedFlyway.validate();
        assertEquals(SERVICE_VERSIONS, serviceMigrations(restartedFlyway).keySet());

        List<String> freshSchema = serviceSchema(freshDatabase);
        List<String> upgradedSchema = serviceSchema(upgradeDatabase);
        assertEquals(freshSchema, upgradedSchema, () -> schemaDifference(freshSchema, upgradedSchema));
        assertTrue(freshSchema.stream().anyMatch(statement -> statement.toUpperCase(Locale.ROOT)
                .contains("SERVICE_INSTALLED_ASSET")), "Service-owned DDL was not captured");
    }

    private static FlywaySettings canonicalSettings() throws Exception {
        Properties properties = new Properties();
        try (InputStream input = ServiceFlywayRegistrationTest.class.getResourceAsStream("/application.properties")) {
            assertNotNull(input, "Canonical application.properties is missing");
            properties.load(input);
        }
        String locations = properties.getProperty("spring.flyway.locations");
        assertNotNull(locations, "Canonical Flyway locations are missing");
        List<String> parsedLocations = Arrays.stream(locations.split(","))
                .map(String::trim)
                .toList();
        return new FlywaySettings(parsedLocations,
                Boolean.parseBoolean(properties.getProperty("spring.flyway.out-of-order")),
                Boolean.parseBoolean(properties.getProperty("spring.flyway.validate-on-migrate")));
    }

    private static Flyway flyway(Path database, List<String> locations, FlywaySettings settings) {
        return Flyway.configure()
                .dataSource(databaseUrl(database), "sa", "")
                .locations(locations.toArray(String[]::new))
                .outOfOrder(settings.outOfOrder())
                .validateOnMigrate(settings.validateOnMigrate())
                .load();
    }

    /**
     * Selects applied migrations in Service's reserved {@code V16xxx} version range. Selecting by
     * script-name substring wrongly matched other modules' scripts such as
     * {@code V18008__workforce_service_appointments.sql}; any genuine new Service version still
     * falls inside the range and is caught by the exact expected-set assertions.
     */
    private static Map<String, MigrationInfo> serviceMigrations(Flyway flyway) {
        Map<String, MigrationInfo> migrations = new TreeMap<>();
        for (MigrationInfo migration : flyway.info().applied()) {
            if (migration.getVersion() != null && SERVICE_VERSION_RANGE.matcher(migration.getVersion().getVersion()).matches()) {
                migrations.put(migration.getVersion().getVersion(), migration);
            }
        }
        return migrations;
    }

    private static Map<String, Integer> checksums(Map<String, MigrationInfo> migrations) {
        Map<String, Integer> checksums = new TreeMap<>();
        migrations.forEach((version, migration) -> checksums.put(version, migration.getChecksum()));
        return checksums;
    }

    private static List<String> serviceSchema(Path database) throws SQLException {
        List<String> statements = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(databaseUrl(database), "sa", "");
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SCRIPT NODATA")) {
            while (result.next()) {
                String ddl = result.getString(1).trim();
                if (!ddl.startsWith("--") && ddl.toUpperCase(Locale.ROOT).contains("SERVICE_")) {
                    String normalized = ddl.replaceAll(
                            "\\\"PUBLIC\\\"\\.\\\"CONSTRAINT_[A-F0-9_]+\\\"",
                            "\"PUBLIC\".\"GENERATED_CONSTRAINT\"");
                    statements.add(normalized);
                }
            }
        }
        return statements.stream().sorted().toList();
    }

    private static String schemaDifference(List<String> fresh, List<String> upgraded) {
        List<String> missing = fresh.stream().filter(statement -> !upgraded.contains(statement)).limit(10).toList();
        List<String> extra = upgraded.stream().filter(statement -> !fresh.contains(statement)).limit(10).toList();
        return "Missing from upgraded Service schema: " + missing + "; extra in upgraded schema: " + extra;
    }

    private static String databaseUrl(Path database) {
        return "jdbc:h2:file:" + database.toAbsolutePath().normalize();
    }

    private record FlywaySettings(List<String> locations, boolean outOfOrder, boolean validateOnMigrate) {
    }
}