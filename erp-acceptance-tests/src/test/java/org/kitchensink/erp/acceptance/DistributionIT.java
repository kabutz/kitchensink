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
            assertTrue(page.body().contains("KitchenSink Europe Ltd."));
            assertEquals(200, get(client, base.resolve("/webjars/bootstrap/5.3.8/css/bootstrap.min.css")).statusCode());
            assertEquals(403, get(client, base.resolve("/audit")).statusCode());
            assertEquals("UP", get(client, base.resolve("/health")).body());
            assertEquals(403, post(client, base.resolve("/organization"), "name=Denied").statusCode());
            assertEquals(403, post(client, base.resolve("/organization"), "name=Denied&_csrf=invalid").statusCode());
            assertEquals(302, post(client, base.resolve("/entity"),
                    "code=BLOCK&name=Blocked&currency=EUR&_csrf=" + csrf(page.body())).statusCode());
            assertTrue(get(client, base).body().contains("Administrator role required."));
            page = get(client, base);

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
            HttpResponse<String> search = get(client, base.resolve("/audit?text=KITCHEN"));
            assertEquals(200, search.statusCode());
            assertTrue(search.body().contains("Organization renamed to Test Kitchen"));
            assertTrue(get(client, base.resolve("/audit?text=missing")).body().contains("No matching audit events."));
            assertEquals(400, get(client, base.resolve("/audit?page=-1")).statusCode());
            assertEquals(400, get(client, base.resolve("/audit?page=1001")).statusCode());
            for (int i = 0; i < 11; i++) {
                assertEquals(302, post(client, base.resolve("/organization"),
                        "name=Batch+" + i + "&_csrf=" + csrf(page.body())).statusCode());
            }
            search = get(client, base.resolve("/audit?text=Batch"));
            assertTrue(search.body().contains("Batch 10"));
            assertTrue(search.body().contains("Next</a>"));
            assertTrue(search.body().contains("text=Batch"));
            assertTrue(get(client, base.resolve("/audit?text=Batch&page=1")).body().contains("Batch 0"));
            search = get(client, base.resolve("/audit"));
            assertTrue(search.body().contains("Next</a>"));
            search = get(client, base.resolve("/audit?page=1"));
            assertTrue(search.body().contains("Organization renamed to Test Kitchen"));
            assertTrue(search.body().contains("Previous</a>"));
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity"),
                    "code=KS-GBP&name=KitchenSink+Britain&currency=GBP&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Legal entity created."));
            assertTrue(page.body().contains("KS-GBP - KitchenSink Britain"));
            assertEquals(302, post(client, base.resolve("/entity"),
                    "code=KS-GBP&name=Duplicate&currency=GBP&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Legal entity reference already exists."));
            assertEquals(302, post(client, base.resolve("/entity/select"), "id=99999&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Legal entity not found."));
            assertEquals(302, post(client, base.resolve("/entity/select"), "id=2&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("KitchenSink Britain (GBP)"));
            HttpResponse<String> attachmentPage = get(client, base.resolve("/attachments"));
            assertTrue(attachmentPage.body().contains("No matching attachments for this entity."));
            assertEquals(403, upload(client, base.resolve("/attachments"), "invalid",
                    "blocked.txt", "Blocked").statusCode());
            assertEquals(302, upload(client, base.resolve("/attachments"), csrf(attachmentPage.body()),
                    "example.txt", "Example attachment").statusCode());
            attachmentPage = get(client, base.resolve("/attachments"));
            assertTrue(attachmentPage.body().contains("Attachment uploaded."));
            assertTrue(attachmentPage.body().contains("example.txt"));
            assertTrue(get(client, base.resolve("/attachments?text=EXAMPLE")).body().contains("example.txt"));
            assertTrue(get(client, base.resolve("/attachments?text=missing")).body().contains("No matching attachments"));
            HttpResponse<String> downloaded = get(client, base.resolve("/attachments/download?id=1"));
            assertEquals(200, downloaded.statusCode());
            assertEquals("Example attachment", downloaded.body());
            assertTrue(downloaded.headers().firstValue("Content-Disposition").orElseThrow().startsWith("attachment;"));
            assertEquals("nosniff", downloaded.headers().firstValue("X-Content-Type-Options").orElseThrow());
            assertEquals(302, upload(client, base.resolve("/attachments"), csrf(attachmentPage.body()),
                    "maximum.bin", "x".repeat(1048576)).statusCode());
            attachmentPage = get(client, base.resolve("/attachments"));
            assertTrue(attachmentPage.body().contains("1048576 bytes"));
            assertEquals(1048576, get(client, base.resolve("/attachments/download?id=2")).body().length());
            assertEquals(302, post(client, base.resolve("/attachments/archive"),
                    "id=1&archived=true&_csrf=" + csrf(attachmentPage.body())).statusCode());
            attachmentPage = get(client, base.resolve("/attachments"));
            assertTrue(attachmentPage.body().contains("example.txt (archived)"));
            assertEquals(404, get(client, base.resolve("/attachments/download?id=1")).statusCode());
            assertEquals(302, post(client, base.resolve("/attachments/archive"),
                    "id=1&archived=false&_csrf=" + csrf(attachmentPage.body())).statusCode());
            attachmentPage = get(client, base.resolve("/attachments"));
            assertTrue(attachmentPage.body().contains("Attachment status saved."));
            assertEquals("Example attachment", get(client, base.resolve("/attachments/download?id=1")).body());
            assertEquals(302, post(client, base.resolve("/attachments/archive"),
                    "id=2&archived=true&_csrf=" + csrf(attachmentPage.body())).statusCode());
            attachmentPage = get(client, base.resolve("/attachments"));
            assertTrue(attachmentPage.body().contains("maximum.bin (archived)"));
            assertEquals(302, upload(client, base.resolve("/attachments"), csrf(attachmentPage.body()),
                    "../unsafe.txt", "Blocked").statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("without paths."));
            assertEquals(302, upload(client, base.resolve("/attachments"), csrf(page.body()),
                    "large.txt", "x".repeat(1048577)).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Attachment must contain 1 to 1048576 bytes."));
            for (int i = 0; i < 9; i++) {
                assertEquals(302, upload(client, base.resolve("/attachments"), csrf(page.body()),
                        "list-" + i + ".txt", "listed").statusCode());
            }
            attachmentPage = get(client, base.resolve("/attachments"));
            assertTrue(attachmentPage.body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/attachments?page=1")).body().contains("Previous</a>"));
            assertEquals(302, post(client, base.resolve("/units"),
                    "code=OPS&name=Operations&parentId=&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Organization unit created."));
            assertTrue(page.body().contains("OPS - Operations (ID 1)"));
            assertEquals(302, post(client, base.resolve("/units"),
                    "code=WAREHOUSE&name=Warehouse&parentId=1&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("WAREHOUSE - Warehouse (ID 2)"));
            assertTrue(page.body().contains("parent ID 1"));
            assertEquals(302, post(client, base.resolve("/units/move"),
                    "id=1&parentId=2&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("A unit cannot be its own ancestor."));
            assertEquals(302, post(client, base.resolve("/units/move"),
                    "id=2&parentId=&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Organization unit parent saved."));
            assertEquals(302, post(client, base.resolve("/units/rename"),
                    "id=2&name=Distribution&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Organization unit name saved."));
            assertTrue(page.body().contains("WAREHOUSE - Distribution (ID 2)"));
            assertEquals(302, post(client, base.resolve("/units/status"),
                    "id=2&active=false&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Organization unit status saved."));
            assertTrue(page.body().contains("Activate unit"));
            assertTrue(page.body().contains("Display time zone: UTC"));
            assertEquals(302, post(client, base.resolve("/entity/time-zone"),
                    "timeZone=Europe%2FLondon&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Entity time zone saved."));
            assertTrue(page.body().contains("Display time zone: Europe/London"));
            assertEquals(302, post(client, base.resolve("/entity/time-zone"),
                    "timeZone=Invalid%2FZone&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Enter UTC or a valid IANA time zone."));
            assertEquals(302, post(client, base.resolve("/locations"),
                    "code=DEPOT&name=Britain+Depot&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Location created."));
            assertTrue(page.body().contains("DEPOT - Britain Depot"));
            assertEquals(302, post(client, base.resolve("/locations/unit"),
                    "id=1&unitId=2&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Location unit saved."));
            assertTrue(page.body().contains(" - unit ID 2"));
            assertEquals(302, post(client, base.resolve("/locations/address"),
                    "id=1&address=123+Example+Road&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Location address saved."));
            assertTrue(page.body().contains("123 Example Road"));
            assertEquals(302, post(client, base.resolve("/locations/rename"),
                    "id=1&name=Britain+Distribution&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Location name saved."));
            assertTrue(page.body().contains("DEPOT - Britain Distribution"));
            assertEquals(302, post(client, base.resolve("/locations/status"),
                    "id=1&active=false&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Location status saved."));
            assertTrue(page.body().contains(" INACTIVE"));
            assertEquals(302, post(client, base.resolve("/locations"),
                    "code=DEPOT&name=Duplicate&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Location reference already exists in this entity."));
            assertEquals(302, post(client, base.resolve("/number-series"),
                    "code=SALES&prefix=S-&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Number series created."));
            assertTrue(page.body().contains("SALES: S- (next 1)"));
            assertEquals(302, post(client, base.resolve("/number-series/allocate"),
                    "code=SALES&requestKey=order-1&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Allocated reference: S-1"));
            assertEquals(302, post(client, base.resolve("/number-series/allocate"),
                    "code=SALES&requestKey=order-1&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Allocated reference: S-1"));
            assertTrue(page.body().contains("SALES: S- (next 2)"));
            assertEquals(302, post(client, base.resolve("/fiscal-period"),
                    "name=FY28&startsOn=2028-01-01&endsOn=2028-12-31&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Fiscal period created."));
            assertTrue(page.body().contains("FY28: 2028-01-01 to 2028-12-31"), page.body());
            assertEquals(302, post(client, base.resolve("/fiscal-period/close"),
                    "id=1&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Fiscal period closed."));
            assertTrue(page.body().contains(" CLOSED"));
            HttpResponse<String> jobPage = get(client, base.resolve("/jobs"));
            assertEquals(200, jobPage.statusCode());
            assertTrue(jobPage.body().contains("No completed snapshots."));
            assertEquals(403, post(client, base.resolve("/jobs/configuration-snapshot"), "").statusCode());
            assertEquals(302, post(client, base.resolve("/jobs/configuration-snapshot"),
                    "_csrf=" + csrf(jobPage.body())).statusCode());
            jobPage = get(client, base.resolve("/jobs"));
            assertTrue(jobPage.body().contains("Configuration snapshot completed."));
            assertTrue(jobPage.body().contains("Open periods: 0; active locations: 0; inactive locations: 1; active units: 1; inactive units: 1"));
            for (int i = 0; i < 10; i++) {
                assertEquals(302, post(client, base.resolve("/jobs/configuration-snapshot"),
                        "_csrf=" + csrf(jobPage.body())).statusCode());
            }
            jobPage = get(client, base.resolve("/jobs"));
            assertTrue(jobPage.body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/jobs?page=1")).body().contains("Previous</a>"));
            assertEquals(400, get(client, base.resolve("/jobs?page=-1")).statusCode());
            assertEquals(302, post(client, base.resolve("/notifications"),
                    "recipient=viewer&message=Britain+notice&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Local notification sent."));
            assertFalse(page.body().contains(">Britain notice</span>"));
            for (int i = 0; i < 11; i++) {
                assertEquals(302, post(client, base.resolve("/notifications"),
                        "recipient=viewer&message=Paged+notice+" + i + "&_csrf=" + csrf(page.body())).statusCode());
            }
            assertTrue(get(client, base.resolve("/notifications?text=Paged")).body().contains("No matching notifications."));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=viewer&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertFalse(page.body().contains("Audit trail"));
            assertEquals(403, get(client, base.resolve("/jobs")).statusCode());
            assertEquals(302, post(client, base.resolve("/jobs/configuration-snapshot"),
                    "_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Administrator role required."));
            assertTrue(page.body().contains("KitchenSink Britain (GBP)"));
            assertEquals(302, post(client, base.resolve("/units"),
                    "code=NO&name=Denied&parentId=&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Administrator role required."));
            assertTrue(page.body().contains("WAREHOUSE - Distribution (ID 2)"));
            assertTrue(page.body().contains(">Britain notice</span>"));
            attachmentPage = get(client, base.resolve("/attachments?text=example"));
            assertTrue(attachmentPage.body().contains("example.txt"));
            assertEquals(302, upload(client, base.resolve("/attachments"), csrf(page.body()),
                    "viewer.txt", "Denied").statusCode());
            assertTrue(get(client, base).body().contains("Administrator role required."));
            page = get(client, base);
            assertTrue(page.body().contains("[Europe/London]"));
            search = get(client, base.resolve("/notifications?text=pAgEd"));
            assertEquals(200, search.statusCode());
            assertTrue(search.body().contains("Paged notice 10"));
            assertTrue(search.body().contains("[Europe/London]"));
            assertTrue(search.body().contains("Next</a>"));
            search = get(client, base.resolve("/notifications?text=pAgEd&page=1"));
            assertTrue(search.body().contains("Paged notice 0"));
            assertTrue(search.body().contains("Previous</a>"));
            assertEquals(400, get(client, base.resolve("/notifications?page=-1")).statusCode());
            assertEquals(302, post(client, base.resolve("/entity/select"), "id=1&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertFalse(page.body().contains(">Britain notice</span>"));
            assertFalse(page.body().contains("DEPOT - Britain Distribution"));
            assertEquals(404, get(client, base.resolve("/attachments/download?id=1")).statusCode());
            assertTrue(page.body().contains("Display time zone: UTC"));
            assertTrue(get(client, base.resolve("/notifications?text=Paged")).body().contains("No matching notifications."));
            assertEquals(302, post(client, base.resolve("/notifications/read"), "id=1&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Notification not found."));
            assertEquals(302, post(client, base.resolve("/entity/select"), "id=2&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/notifications/read"), "id=1&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Notification marked read."));
            assertTrue(page.body().contains(" (read)"));
            assertEquals(302, post(client, base.resolve("/entity/rename"),
                    "name=Denied&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Administrator role required."));
            assertTrue(page.body().contains("KitchenSink Britain (GBP)"));
            assertEquals(302, post(client, base.resolve("/locations/status"),
                    "id=1&active=true&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Administrator role required."));
            assertTrue(page.body().contains(" INACTIVE"));
            assertEquals(302, post(client, base.resolve("/entity/time-zone"),
                    "timeZone=UTC&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Administrator role required."));
            assertTrue(page.body().contains("Display time zone: Europe/London"));
            assertEquals(403, get(client, base.resolve("/audit?text=Batch")).statusCode());
            assertEquals(302, post(client, base.resolve("/persona"), "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/rename"),
                    "name=KitchenSink+UK&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Legal entity name saved."));
            assertTrue(page.body().contains("KitchenSink UK (GBP)"));
            assertTrue(page.body().contains("DEPOT - Britain Distribution"));
            HttpClient viewerClient = HttpClient.newBuilder().cookieHandler(new CookieManager())
                    .connectTimeout(Duration.ofSeconds(2)).build();
            HttpResponse<String> viewerPage = get(viewerClient, base);
            assertEquals(302, post(viewerClient, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(viewerPage.body())).statusCode());
            viewerPage = get(viewerClient, base);
            assertTrue(viewerPage.body().contains(">Britain notice</span>"));
            assertEquals(302, post(client, base.resolve("/entity/viewer-access"),
                    "allowed=false&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Viewer access: revoked"));
            jobPage = get(client, base.resolve("/jobs"));
            assertTrue(jobPage.body().contains("Open periods: 0; active locations: 0; inactive locations: 1; active units: 1; inactive units: 1"));
            assertEquals(403, get(viewerClient, base.resolve("/notifications")).statusCode());
            assertEquals(403, get(viewerClient, base.resolve("/attachments/download?id=1")).statusCode());
            assertEquals(302, post(viewerClient, base.resolve("/notifications/read"),
                    "id=1&_csrf=" + csrf(viewerPage.body())).statusCode());
            viewerPage = get(viewerClient, base);
            assertTrue(viewerPage.body().contains("previously selected entity is no longer available"));
            assertFalse(viewerPage.body().contains(">Britain notice</span>"));
            assertFalse(viewerPage.body().contains("KS-GBP - KitchenSink UK"));
            assertEquals(302, post(viewerClient, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(viewerPage.body())).statusCode());
            assertTrue(get(viewerClient, base).body().contains("Entity access denied."));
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
            assertTrue(page.body().contains("Batch 10"));
            assertFalse(page.body().contains("KS-GBP - KitchenSink UK"));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"), "id=2&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("KitchenSink UK (GBP)"));
            assertTrue(page.body().contains("DEPOT - Britain Distribution"));
            assertTrue(page.body().contains(" INACTIVE"));
            assertTrue(page.body().contains("WAREHOUSE - Distribution (ID 2)"));
            assertTrue(page.body().contains(" - top level"));
            assertTrue(page.body().contains("Activate unit"));
            assertTrue(page.body().contains(" - unit ID 2"));
            assertTrue(page.body().contains("123 Example Road"));
            assertTrue(page.body().contains("Viewer access: revoked"));
            assertTrue(get(client, base.resolve("/jobs")).body().contains("Open periods: 0; active locations: 0; inactive locations: 1; active units: 1; inactive units: 1"));
            assertEquals(302, post(client, base.resolve("/entity/viewer-access"),
                    "allowed=true&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Viewer access: granted"));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=viewer&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains(">Britain notice</span>"));
            assertTrue(page.body().contains("Display time zone: Europe/London"));
            assertTrue(page.body().contains("[Europe/London]"));
            assertTrue(page.body().contains(" (read)"));
            assertEquals("Example attachment", get(client, base.resolve("/attachments/download?id=1")).body());
            assertEquals(404, get(client, base.resolve("/attachments/download?id=2")).statusCode());
            assertEquals(302, post(client, base.resolve("/persona"), "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("SALES: S- (next 2)"));
            assertTrue(page.body().contains("FY28: 2028-01-01 to 2028-12-31"));
            assertTrue(page.body().contains(" CLOSED"));
            assertEquals(302, post(client, base.resolve("/number-series/allocate"),
                    "code=SALES&requestKey=order-1&_csrf=" + csrf(page.body())).statusCode());
            assertTrue(get(client, base).body().contains("Allocated reference: S-1"));
            assertTrue(get(client, base.resolve("/audit?text=Test+Kitchen")).body().contains("Organization renamed to Test Kitchen"));
            assertTrue(get(client, base.resolve("/audit?text=KS-GBP")).body().contains("Legal entity created: KS-GBP"));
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

    private static HttpResponse<String> upload(HttpClient client, URI uri, String token,
                                               String filename, String content) throws Exception {
        String boundary = "kitchensink-test-boundary";
        String body = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"_csrf\"\r\n\r\n"
                + token + "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + filename + "\"\r\nContent-Type: application/octet-stream\r\n\r\n" + content
                + "\r\n--" + boundary + "--\r\n";
        return client.send(HttpRequest.newBuilder(uri)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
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
