// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies the packaged Flyway ordering and validation policy with disposable file databases. */
class LateMigrationPolicyIT {
    private static final String LATE_VERSION = "1";
    private static final String FIXTURE = "/late-migration/V00001__late_policy_probe.sql";
    private static final Duration STARTUP_TIMEOUT = Duration.ofSeconds(30);

    @TempDir
    Path temporary;

    @Test
    void canonicalPolicyHandlesFreshUpgradeAndChangedChecksum() throws Exception {
        FlywaySettings settings = packagedSettings();
        Path lateLocation = copyLateLocation(temporary.resolve("late-location"));
        String locationsWithLate = appendLocation(settings.locations(), lateLocation);

        Path freshDatabase = temporary.resolve("fresh/kitchensink");
        startApplication(freshDatabase, locationsWithLate, temporary.resolve("fresh.log"));
        MigrationInfo freshLate = migration(freshDatabase, locationsWithLate, settings, LATE_VERSION,
                temporary.resolve("fresh.log"));
        assertEquals(MigrationState.SUCCESS, freshLate.getState());

        Path upgradeDatabase = temporary.resolve("upgrade/kitchensink");
        startApplication(upgradeDatabase, settings.locations(), temporary.resolve("baseline.log"));
        MigrationInfo baselineHead = latestApplied(upgradeDatabase, settings.locations(), settings);
        assertTrue(baselineHead.getVersion().compareTo(freshLate.getVersion()) > 0);

        startApplication(upgradeDatabase, locationsWithLate, temporary.resolve("upgrade.log"));
        MigrationInfo upgradeLate = migration(upgradeDatabase, locationsWithLate, settings, LATE_VERSION,
                temporary.resolve("upgrade.log"));
        assertEquals(MigrationState.OUT_OF_ORDER, upgradeLate.getState());
        List<String> freshSchema = schema(freshDatabase);
        List<String> upgradedSchema = schema(upgradeDatabase);
        assertEquals(freshSchema, upgradedSchema, () -> schemaDifference(freshSchema, upgradedSchema));
        assertTrue(freshSchema.stream().anyMatch(statement ->
                statement.toUpperCase(Locale.ROOT).contains("LATE_POLICY_PROBE")));

        Files.writeString(lateLocation.resolve("V00001__late_policy_probe.sql"),
                Files.readString(lateLocation.resolve("V00001__late_policy_probe.sql"))
                        + "\nCREATE TABLE checksum_mutation_probe (id INTEGER PRIMARY KEY);\n");
        Path validationLog = temporary.resolve("checksum-validation.log");
        Process invalidated = start(upgradeDatabase, locationsWithLate, validationLog, availablePort());
        if (!invalidated.waitFor(STARTUP_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
            stop(invalidated);
            fail("Changed migration checksum did not stop application startup. " + Files.readString(validationLog));
        }
        String output = Files.readString(validationLog);
        assertNotEquals(0, invalidated.exitValue(), output);
        assertTrue(output.toLowerCase(Locale.ROOT).contains("checksum mismatch"), output);
        assertTrue(output.contains("00001"), output);
    }

    private FlywaySettings packagedSettings() throws IOException {
        String version = System.getProperty("erp.version");
        assertNotNull(version, "Failsafe must set the application version");
        Path appJar = Path.of("..", "erp-app", "target", "distribution", "lib",
                "erp-app-" + version + ".jar");
        Properties properties = new Properties();
        try (JarFile jar = new JarFile(appJar.toFile())) {
            var applicationProperties = jar.getJarEntry("application.properties");
            assertNotNull(applicationProperties, "Packaged application.properties is missing");
            try (InputStream input = jar.getInputStream(applicationProperties)) {
                properties.load(input);
            }
        }
        boolean outOfOrder = Boolean.parseBoolean(properties.getProperty("spring.flyway.out-of-order"));
        boolean validateOnMigrate = Boolean.parseBoolean(properties.getProperty("spring.flyway.validate-on-migrate"));
        assertTrue(outOfOrder, "Packaged canonical out-of-order policy is not enabled");
        assertTrue(validateOnMigrate, "Packaged canonical migration validation is not enabled");
        String locations = properties.getProperty("spring.flyway.locations");
        assertNotNull(locations, "Packaged canonical migration locations are missing");
        return new FlywaySettings(locations, outOfOrder, validateOnMigrate);
    }

    private Path copyLateLocation(Path location) throws IOException {
        Files.createDirectories(location);
        try (InputStream fixture = getClass().getResourceAsStream(FIXTURE)) {
            assertNotNull(fixture, "Test-only late migration fixture is missing");
            Files.copy(fixture, location.resolve("V00001__late_policy_probe.sql"));
            return location;
        }
    }

    private static String appendLocation(String canonicalLocations, Path location) {
        String absolutePath = location.toAbsolutePath().normalize().toString();
        assertFalse(absolutePath.contains(","), "Flyway locations cannot contain commas");
        return canonicalLocations + ",filesystem:" + absolutePath;
    }

    private static MigrationInfo migration(Path database, String locations, FlywaySettings settings,
                                           String version, Path startupLog) throws IOException {
        MigrationInfo[] applied = flyway(database, locations, settings).info().applied();
        MigrationVersion expected = MigrationVersion.fromVersion(version);
        for (MigrationInfo info : applied) {
            if (info.getVersion() != null && info.getVersion().compareTo(expected) == 0) {
                return info;
            }
        }
        List<String> appliedStates = Arrays.stream(applied)
                .map(info -> info.getVersion() + "=" + info.getState()).toList();
        throw new AssertionError("Migration version " + version + " was not applied; Flyway reports "
                + appliedStates + System.lineSeparator() + Files.readString(startupLog));
    }

    private static MigrationInfo latestApplied(Path database, String locations, FlywaySettings settings) {
        return Arrays.stream(flyway(database, locations, settings).info().applied())
                .max(Comparator.comparing(MigrationInfo::getVersion))
                .orElseThrow(() -> new AssertionError("No canonical migrations were applied"));
    }

    private static Flyway flyway(Path database, String locations, FlywaySettings settings) {
        return Flyway.configure()
                .dataSource(databaseUrl(database), "sa", "")
                .locations(Arrays.stream(locations.split(",")).map(String::trim).toArray(String[]::new))
                .outOfOrder(settings.outOfOrder())
                .validateOnMigrate(settings.validateOnMigrate())
                .load();
    }

    private static List<String> schema(Path database) throws SQLException {
        List<String> statements = new ArrayList<>();
        // Keep all DDL; discard row-count comments and normalize only H2-generated SA hashes and constraint names.
        try (Connection connection = DriverManager.getConnection(databaseUrl(database), "sa", "");
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SCRIPT NODATA")) {
            while (result.next()) {
                String ddl = result.getString(1).trim();
                if (!ddl.startsWith("--")) {
                    String normalized = ddl.replaceAll(
                            "(CREATE USER IF NOT EXISTS \"SA\" SALT ')[^']+(' HASH ')[^']+(' ADMIN;)",
                            "$1<SALT>$2<HASH>$3");
                    statements.add(normalized.replaceAll("\\\"PUBLIC\\\"\\.\\\"CONSTRAINT_[A-F0-9_]+\\\"",
                            "\"PUBLIC\".\"GENERATED_CONSTRAINT\""));
                }
            }
        }
        return statements.stream().sorted().toList();
    }

    private static String schemaDifference(List<String> fresh, List<String> upgraded) {
        List<String> missing = fresh.stream().filter(statement -> !upgraded.contains(statement)).limit(10).toList();
        List<String> extra = upgraded.stream().filter(statement -> !fresh.contains(statement)).limit(10).toList();
        return "Missing from upgraded schema: " + missing + "; extra in upgraded schema: " + extra;
    }

    private void startApplication(Path database, String locations, Path log) throws Exception {
        Files.createDirectories(database.getParent());
        int port = availablePort();
        Process application = start(database, locations, log, port);
        try {
            awaitHealth(port, application, log);
        } finally {
            stop(application);
        }
    }

    private static int availablePort() throws IOException {
        try (ServerSocket socket = new ServerSocket()) {
            socket.bind(new InetSocketAddress("127.0.0.1", 0));
            return socket.getLocalPort();
        }
    }

    private Process start(Path database, String locations, Path log, int port) throws IOException {
        Path lib = Path.of("..", "erp-app", "target", "distribution", "lib").toAbsolutePath().normalize();
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        String agent = ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .filter(argument -> argument.startsWith("-javaagent:") && argument.contains("jacoco"))
                .findFirst().orElseThrow(() -> new IllegalStateException("JaCoCo agent is required"));
        String childAgent = agent.substring(0, agent.indexOf('=')) + "=destfile="
                + Path.of("target", "jacoco-it.exec").toAbsolutePath() + ",append=true";
        List<String> command = new ArrayList<>(List.of(java.toString(), childAgent, "--add-modules",
                "ALL-MODULE-PATH", "--module-path", lib.toString(), "--module",
                "org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication",
                "--server.port=" + port, "--spring.datasource.url=" + databaseUrl(database),
                "--spring.flyway.locations=" + locations));
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
    }

    private static void awaitHealth(int port, Process application, Path log) throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        URI health = URI.create("http://127.0.0.1:" + port + "/health");
        long deadline = System.nanoTime() + STARTUP_TIMEOUT.toNanos();
        while (System.nanoTime() < deadline && application.isAlive()) {
            try {
                HttpResponse<String> response = client.send(
                        HttpRequest.newBuilder(health).timeout(Duration.ofSeconds(5)).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(200, response.statusCode(), response.body());
                assertEquals("UP", response.body());
                return;
            } catch (IOException ignored) {
                new CountDownLatch(1).await(100, TimeUnit.MILLISECONDS);
            }
        }
        fail("Application did not become healthy; process alive: " + application.isAlive()
                + System.lineSeparator() + Files.readString(log));
    }

    private static void stop(Process application) throws InterruptedException {
        if (!application.isAlive()) {
            return;
        }
        application.destroy();
        if (!application.waitFor(10, TimeUnit.SECONDS)) {
            application.destroyForcibly();
            assertTrue(application.waitFor(10, TimeUnit.SECONDS), "Application process did not stop");
        }
    }

    private static String databaseUrl(Path database) {
        return "jdbc:h2:file:" + database.toAbsolutePath().normalize();
    }

    private record FlywaySettings(String locations, boolean outOfOrder, boolean validateOnMigrate) {}
}