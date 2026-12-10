// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.jacoco.core.analysis.Analyzer;
import org.jacoco.core.analysis.CoverageBuilder;
import org.jacoco.core.analysis.ICounter;
import org.jacoco.core.tools.ExecFileLoader;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.CookieManager;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises the actual module-path distribution with a temporary file database. */
class DistributionIT {
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @TempDir
    Path temporary;

    /**
     * Checks HTTP, CSRF, session roles, audit, Bootstrap and restart persistence.
     * @throws Exception if the child process or HTTP exchange fails
     */
    @Test
    void localWorkflowPersistsAcrossRestart() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("server.log");
        Process server = start(port, log);
        try {
            HttpResponse<String> page = awaitServer(client, base, server);
            assertEquals(200, page.statusCode());
            assertTrue(page.body().contains("Everything But the Kitchen Sink Ltd."));
            assertEquals(200, get(client, base.resolve("/webjars/bootstrap/5.3.8/css/bootstrap.min.css")).statusCode());
            assertEquals("UP", get(client, base.resolve("/health")).body());
            assertEquals(403, post(client, base.resolve("/organization"), "name=Denied").statusCode());
            assertEquals(403, post(client, base.resolve("/organization"), "name=Denied&_csrf=invalid").statusCode());

            String token = csrf(page.body());
            assertEquals(302, post(client, base.resolve("/organization"), "name=Denied&_csrf=" + token).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Administrator role required."));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=invalid&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Unknown persona."));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Audit trail"));
            assertEquals(302, post(client, base.resolve("/organization"),
                    "name=Test+Kitchen&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Test Kitchen"));
            assertTrue(page.body().contains("Organization renamed to Test Kitchen"));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=viewer&_csrf=" + csrf(page.body())).statusCode());
            assertFalse(get(client, base).body().contains("Audit trail"));
        } finally {
            stop(server);
        }
        String output = Files.readString(log);
        assertTrue(output.contains("Verified named module: org.kitchensink.erp.app"), output);
        assertTrue(output.contains("Verified named module: org.kitchensink.erp.foundation"), output);
        assertTrue(output.contains("Verified named module: org.kitchensink.erp.platform"), output);

        server = start(port, log);
        try {
            HttpResponse<String> page = awaitServer(client, base, server);
            assertTrue(page.body().contains("Test Kitchen"));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            assertTrue(get(client, base).body().contains("Organization renamed to Test Kitchen"));
        } finally {
            stop(server);
        }
        verifyCoverage();
    }

    private static void verifyCoverage() throws IOException {
        ExecFileLoader data = new ExecFileLoader();
        data.load(Path.of("..", "erp-app", "target", "jacoco.exec").toFile());
        data.load(Path.of("target", "jacoco-it.exec").toFile());
        CoverageBuilder total = new CoverageBuilder();
        for (String module : new String[]{"erp-app", "erp-platform", "erp-foundation"}) {
            Path jar = moduleJar(module);
            new Analyzer(data.getExecutionDataStore(), total).analyzeAll(jar.toFile());
        }
        assertCoverage(total.getBundle("all").getLineCounter(), 0.80, "overall line");
        assertCoverage(total.getBundle("all").getBranchCounter(), 0.70, "overall branch");

        CoverageBuilder platform = new CoverageBuilder();
        new Analyzer(data.getExecutionDataStore(), platform)
                .analyzeAll(moduleJar("erp-platform").toFile());
        assertCoverage(platform.getBundle("platform").getLineCounter(), 0.90, "platform line");
        assertCoverage(platform.getBundle("platform").getBranchCounter(), 0.85, "platform branch");
    }

    private static Path moduleJar(String module) {
        return Path.of("..", module, "target", module + "-" + System.getProperty("erp.version") + ".jar");
    }

    private static void assertCoverage(ICounter counter, double minimum, String label) {
        assertTrue(counter.getTotalCount() > 0, label + " has no measured items");
        assertTrue(counter.getCoveredRatio() >= minimum,
                () -> label + " coverage " + counter.getCoveredRatio() + " is below " + minimum);
    }

    private Process start(int port, Path log) throws IOException {
        Path lib = Path.of("..", "erp-app", "target", "distribution", "lib").toAbsolutePath().normalize();
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        String database = "jdbc:h2:file:" + temporary.resolve("data/kitchensink").toAbsolutePath();
        String agent = ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .filter(arg -> arg.startsWith("-javaagent:") && arg.contains("jacoco"))
                .findFirst().orElseThrow(() -> new IllegalStateException("JaCoCo agent is required"));
        String childAgent = agent.substring(0, agent.indexOf('=')) + "=destfile="
                + Path.of("target", "jacoco-it.exec").toAbsolutePath() + ",append=true";
        return new ProcessBuilder(java.toString(), childAgent, "--add-modules", "ALL-MODULE-PATH",
                "--module-path", lib.toString(), "--module",
                "org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication",
                "--server.port=" + port, "--spring.datasource.url=" + database)
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
    }

    private static void stop(Process server) throws InterruptedException {
        server.destroy();
        if (!server.waitFor(10, TimeUnit.SECONDS)) {
            server.destroyForcibly();
            assertTrue(server.waitFor(10, TimeUnit.SECONDS), "server did not stop");
        }
    }

    private static HttpResponse<String> awaitServer(HttpClient client, URI uri, Process process) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline && process.isAlive()) {
            try {
                return get(client, uri);
            } catch (IOException ex) {
                new CountDownLatch(1).await(100, TimeUnit.MILLISECONDS);
            }
        }
        fail("Server did not start; process alive: " + process.isAlive());
        return null;
    }

    private static HttpResponse<String> get(HttpClient client, URI uri) throws Exception {
        return client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, URI uri, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String csrf(String html) {
        Matcher matcher = CSRF.matcher(html);
        assertTrue(matcher.find(), "CSRF token missing");
        return URLEncoder.encode(matcher.group(1), StandardCharsets.UTF_8);
    }
}
