// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.CookieManager;
import java.net.InetAddress;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies restricted demo-data loader proxies in the packaged named-module application. */
class RestrictedLoaderModulePathIT {
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @TempDir
    Path temporary;

    /**
     * Loads the Tiny recipe through all restricted loader contracts from the packaged module path.
     * @throws Exception if the named-module server or Tiny load fails
     */
    @Test
    void tinySeedInvokesRestrictedLoaderProxiesOnNamedModulePath() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("restricted-loader-server.log");
        Process server = start(port, log);
        try {
            HttpResponse<String> home = awaitServer(client, base, server, log);
            assertEquals(200, home.statusCode(), home.body());
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(home.body()), Duration.ofSeconds(10)).statusCode());

            HttpResponse<String> demoData = get(client, base.resolve("/demo-data"));
            assertEquals(200, demoData.statusCode(), demoData.body());
            HttpResponse<String> load = post(client, base.resolve("/demo-data"),
                    "profile=TINY&endDate=2026-01-01&_csrf=" + csrf(demoData.body()), Duration.ofMinutes(5));
            assertEquals(302, load.statusCode(), load.body() + System.lineSeparator() + logTail(log));

            HttpResponse<String> completed = get(client, base.resolve("/demo-data"));
            assertEquals(200, completed.statusCode(), completed.body());
            assertTrue(completed.body().contains("Fictional demo data is ready."), completed.body());
            assertTrue(completed.body().contains("TINY"), completed.body());
            assertPositiveManifestCount(completed.body(), "Manufacturing production orders");
            assertPositiveManifestCount(completed.body(), "Service tickets");
        } finally {
            stop(server);
        }
    }

    private Process start(int port, Path log) throws IOException {
        Path lib = Path.of("..", "erp-app", "target", "distribution", "lib").toAbsolutePath().normalize();
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        String database = "jdbc:h2:file:" + temporary.resolve("kitchensink").toAbsolutePath();
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        command.addAll(List.of("--add-modules", "ALL-MODULE-PATH", "--module-path", lib.toString(), "--module",
                "org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication",
                "--server.port=" + port, "--spring.datasource.url=" + database,
                "--spring.aop.proxy-target-class=false", "--kitchensink.demo.allow-tiny=true"));
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
    }

    private static HttpResponse<String> awaitServer(HttpClient client, URI uri, Process process, Path log)
            throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (System.nanoTime() < deadline && process.isAlive()) {
            try {
                return get(client, uri);
            } catch (IOException ignored) {
                Thread.sleep(100);
            }
        }
        throw new IOException("Named-module application did not start; process alive: " + process.isAlive()
                + System.lineSeparator() + logTail(log));
    }

    private static void stop(Process process) throws InterruptedException {
        process.destroy();
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            assertTrue(process.waitFor(10, TimeUnit.SECONDS), "server did not stop");
        }
    }

    private static HttpResponse<String> get(HttpClient client, URI uri) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, URI uri, String body, Duration timeout)
            throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri).timeout(timeout)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String csrf(String html) {
        Matcher matcher = CSRF.matcher(html);
        assertTrue(matcher.find(), "CSRF token missing");
        return URLEncoder.encode(matcher.group(1), StandardCharsets.UTF_8);
    }

    private static void assertPositiveManifestCount(String html, String label) {
        Matcher matcher = Pattern.compile("<span>(\\d+)</span> " + Pattern.quote(label)).matcher(html);
        assertTrue(matcher.find(), "Missing manifest count for " + label);
        assertTrue(Integer.parseInt(matcher.group(1)) > 0, "No records reported for " + label);
    }

    private static String logTail(Path log) throws IOException {
        if (!Files.isRegularFile(log)) return "No application log available.";
        String content = Files.readString(log);
        int start = Math.max(0, content.length() - 10_000);
        return content.substring(start);
    }
}