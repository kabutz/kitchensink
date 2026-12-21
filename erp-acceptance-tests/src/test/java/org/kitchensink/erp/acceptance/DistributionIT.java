// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.jacoco.core.analysis.Analyzer;
import org.jacoco.core.analysis.CoverageBuilder;
import org.jacoco.core.analysis.ICounter;
import org.jacoco.core.tools.ExecFileLoader;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.CookieManager;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises the actual module-path distribution with a temporary file database. */
@Execution(ExecutionMode.CONCURRENT)
class DistributionIT {
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final String CHILD_COVERAGE_INCLUDES = String.join(",",
            "org/kitchensink/erp/app/*", "org/kitchensink/erp/platform/*", "org/kitchensink/erp/foundation/*",
            "org/kitchensink/erp/crm/*", "org/kitchensink/erp/catalog/*", "org/kitchensink/erp/pricing/*",
            "org/kitchensink/erp/accounting/*", "org/kitchensink/erp/sales/*",
            "org/kitchensink/erp/subscriptions/*", "org/kitchensink/erp/storefront/*");
    private static final Set<Integer> RESERVED_PORTS = ConcurrentHashMap.newKeySet();
    private static final Object COVERAGE_MERGE_LOCK = new Object();

    @TempDir
    Path temporary;
    private final List<Integer> allocatedPorts = new ArrayList<>();
    private final Map<Process, Path> processLogs = new ConcurrentHashMap<>();
    private final Map<Process, Long> processStartNanos = new ConcurrentHashMap<>();

    @BeforeAll
    static void resetChildCoverage() throws Exception {
        Files.deleteIfExists(Path.of("target", "jacoco-it.exec"));
        if (appCdsEnabled()) createAppCdsArchive();
    }

    @AfterAll
    static void removeAppCdsArchive() throws IOException {
        if (appCdsEnabled()) {
            Files.deleteIfExists(appCdsArchive());
            Files.deleteIfExists(Path.of("target", "distribution-app-cds-training.log"));
        }
    }

    @AfterEach
    void mergeChildCoverageAndReleasePorts() throws IOException {
        try {
            Path perTestCoverage = temporary.resolve("jacoco-it.exec");
            if (childCoverageEnabled() && Files.isRegularFile(perTestCoverage)) {
                Path mergedCoverage = Path.of("target", "jacoco-it.exec");
                synchronized (COVERAGE_MERGE_LOCK) {
                    ExecFileLoader merged = new ExecFileLoader();
                    if (Files.isRegularFile(mergedCoverage)) merged.load(mergedCoverage.toFile());
                    merged.load(perTestCoverage.toFile());
                    merged.save(mergedCoverage.toFile(), false);
                }
            }
        } finally {
            synchronized (RESERVED_PORTS) {
                allocatedPorts.forEach(RESERVED_PORTS::remove);
            }
        }
    }

    private int reservePort() throws IOException {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        synchronized (RESERVED_PORTS) {
            for (int attempt = 0; attempt < 32; attempt++) {
                try (ServerSocket socket = new ServerSocket(0, 1, loopback)) {
                    int port = socket.getLocalPort();
                    if (RESERVED_PORTS.add(port)) {
                        allocatedPorts.add(port);
                        return port;
                    }
                }
            }
        }
        throw new IOException("Unable to reserve a unique loopback port for DistributionIT.");
    }

    /**
     * Checks license and deployment source information in the actual named-module application.
     * @throws Exception if the child process or HTTP exchange fails
     */
    @Test
    void licenseAndCorrespondingSourceSurvivePackagedRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        String source = "https://example.org/source/revision";
        String expectedLicense = Files.readString(Path.of("..", "LICENSE"));
        Path distribution = Path.of("..", "erp-app", "target", "distribution");
        assertEquals(expectedLicense, Files.readString(distribution.resolve("LICENSE")));
        for (String notice : List.of("NOTICE.md", "THIRD-PARTY-NOTICES.md", "CONTRIBUTING.md")) {
            assertTrue(Files.isRegularFile(distribution.resolve(notice)), notice);
        }
        assertEquals(Files.readString(Path.of("..", "THIRD-PARTY-NOTICES.md")),
                Files.readString(distribution.resolve("THIRD-PARTY-NOTICES.md")));
        for (String inventory : List.of("third-party-inventory.md", "third-party-build-inventory.md",
                "third-party-runtime-notices.md", "third-party-build-notices.md")) {
            assertEquals(Files.readString(Path.of("..", "docs", inventory)),
                    Files.readString(distribution.resolve("docs").resolve(inventory)));
        }
        for (String licenseFile : List.of("Apache-2.0.txt", "Classpath-exception-2.0.txt",
                "EPL-1.0.txt", "EPL-2.0.txt", "GPL-2.0-only.txt",
                "H2-2.5.252-CompressLZF-NOTICE.txt", "H2-2.5.252-LICENSE.html",
                "LGPL-2.1-only.txt", "Logback-1.6.6-LICENSE.txt",
                "Micrometer-1.18.0-InternalLogger-NOTICE.txt",
                "MPL-2.0.txt", "Normalize-css-MIT.txt", "Popper-2.11.8-MIT.txt",
                "RFS-10.0.0-MIT.txt", "Spring-Framework-7.1.0-Cglib-ASM-NOTICE.txt",
                "Spring-Framework-7.1.0-LICENSE.txt", "Spring-Framework-7.1.0-NOTICE.txt",
                "Spring-Security-7.2.0-BCrypt-NOTICE.txt", "Thymeleaf-NOTICE.txt",
                "Tomcat-11.0.27-LICENSE.txt", "Tomcat-11.0.27-NOTICE.txt")) {
            assertArrayEquals(Files.readAllBytes(Path.of("..", "third-party", "licenses", licenseFile)),
                    Files.readAllBytes(distribution.resolve("third-party/licenses").resolve(licenseFile)));
        }
        for (String script : List.of("run.sh", "run.cmd", "reset-demo.sh", "reset-demo.cmd",
                "BOOTSTRAP-LICENSE.txt")) {
            assertTrue(Files.isRegularFile(distribution.resolve("scripts").resolve(script)), script);
        }
        assertFalse(Files.exists(distribution.resolve("scripts/assign-issue.sh")));

        for (int attempt = 0; attempt < 2; attempt++) {
            Process server = start(port, temporary.resolve("license-" + attempt + ".log"), -1, source);
            try {
                awaitServer(client, base, server);
                HttpResponse<String> license = get(client, base.resolve("/license"));
                assertEquals(200, license.statusCode());
                assertTrue(license.headers().firstValue("Content-Type").orElse("").contains("text/plain"));
                assertEquals(expectedLicense, license.body());
                HttpResponse<String> about = get(client, base.resolve("/about"));
                assertEquals(200, about.statusCode());
                assertTrue(about.body().contains("href=\"" + source + "\""));
                assertTrue(about.body().contains("https://github.com/kabutz/kitchensink"));
                assertFalse(about.body().contains("has not been configured"));
            } finally {
                stop(server);
            }
        }
    }

    /** A persisted Risk scenario and its exact scores remain readable after a packaged restart. */
    @Test
    void riskScenarioPersistsAcrossPackagedRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        String scenarioName = "RISK-DISTRIBUTION-RESTART";
        String scenarioId;
        List<String> expectedScores;
        Process server = start(port, temporary.resolve("risk-restart-first.log"));
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> scenarios = get(client, base.resolve("/risk/scenarios"));
            assertEquals(200, scenarios.statusCode());
            assertTrue(scenarios.body().contains("Run stress scenario"));
            String body = "name=" + URLEncoder.encode(scenarioName, StandardCharsets.UTF_8)
                    + "&asOf=2030-06-15&fxShock=10&overdueHaircut=20&obsoleteHaircut=30&_csrf="
                    + csrf(scenarios.body());
            HttpResponse<String> created = post(client, base.resolve("/risk/scenarios"), body);
            scenarioId = idFromLocation(created, "/risk/scenarios/");
            HttpResponse<String> detail = get(client, base.resolve("/risk/scenarios/" + scenarioId));
            assertEquals(200, detail.statusCode());
            assertTrue(detail.body().contains(scenarioName));
            expectedScores = scenarioScores(detail.body());
        } finally {
            stop(server);
        }

        server = start(port, temporary.resolve("risk-restart-second.log"));
        try {
            awaitServer(client, base, server);
            HttpResponse<String> detail = get(client, base.resolve("/risk/scenarios/" + scenarioId));
            assertEquals(200, detail.statusCode());
            assertTrue(detail.body().contains(scenarioName));
            assertEquals(expectedScores, scenarioScores(detail.body()));
        } finally {
            stop(server);
        }
    }

    /**
     * A local notification remains in the inbox and does not connect to a configured SMTP sink.
     * @throws Exception if the child process or HTTP exchange fails
     */
    @Test
    void notificationDoesNotContactConfiguredMailServer() throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        int port = reservePort();
        int smtpPort = reservePort();
        try (ServerSocket smtp = new ServerSocket(smtpPort, 5, loopback)) {
            smtp.setSoTimeout(750);
            try (Socket probe = new Socket(loopback, smtp.getLocalPort());
                 Socket accepted = smtp.accept()) {
                assertTrue(probe.isConnected());
                assertTrue(accepted.isConnected());
            }
            URI base = URI.create("http://127.0.0.1:" + port);
            HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                    .connectTimeout(Duration.ofSeconds(2)).build();
            Process server = start(port, temporary.resolve("mail-test.log"), smtp.getLocalPort());
            try {
                HttpResponse<String> page = awaitServer(client, base, server);
                assertEquals(302, post(client, base.resolve("/persona"),
                        "persona=admin&_csrf=" + csrf(page.body())).statusCode());
                page = get(client, base);
                assertEquals(302, post(client, base.resolve("/notifications"),
                        "recipient=viewer&message=Local+only&_csrf=" + csrf(page.body())).statusCode());
                page = get(client, base);
                assertTrue(page.body().contains("Local notification sent."));
                assertEquals(302, post(client, base.resolve("/persona"),
                        "persona=viewer&_csrf=" + csrf(page.body())).statusCode());
                assertTrue(get(client, base).body().contains("Local only"));
                assertThrows(SocketTimeoutException.class, () -> {
                    try (Socket unexpected = smtp.accept()) {
                        assertTrue(unexpected.isConnected());
                    }
                },
                        "Local notification contacted the configured SMTP server");
            } finally {
                stop(server);
            }
        }
    }

    /**
     * Loads Fulfillment routes and module resources from the packaged JPMS distribution.
     * @throws Exception if the named-module server or HTTP checks fail
     */
    @Test
    void fulfillmentWorkbenchRunsFromNamedModuleDistribution() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Process server = start(port, temporary.resolve("fulfillment-server.log"));
        try {
            awaitServer(client, base, server);
            HttpResponse<String> workbench = get(client, base.resolve("/fulfillment"));
            assertEquals(200, workbench.statusCode());
            assertTrue(workbench.body().contains("Warehouse fulfillment"));
            assertTrue(workbench.body().contains("Dispatch and simulated tracking"));
            assertTrue(workbench.body().contains("Approved returns and quarantine receipts"));
            assertEquals(400, get(client, base.resolve("/fulfillment?page=-1")).statusCode());
            assertEquals(404, get(client, base.resolve("/fulfillment/waves/999999")).statusCode());
            assertEquals(404, get(client, base.resolve("/fulfillment/shipments/999999")).statusCode());
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises a persistent Sales shipment through pick, pack, restart, confirmation retry and tracking routes.
     * @throws Exception if the named-module server or HTTP exchange fails
     */
    @Test
    void fulfillmentShipmentHttpPersistsAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("fulfillment-persistence-server.log");
        Process server = start(port, log);
        String businessDate = LocalDate.now(ZoneOffset.UTC).minusDays(1).toString();
        String rateRequestKey = "FUL-HTTP-RATE";
        String eventKey = "FUL-HTTP-EVENT";
        String eventDetail = "Freight departed the local depot";
        String shipmentReference = "FUL-HTTP-SHIP";
        String orderId;
        String shipmentId;
        String selectedRateId;
        String trackingNumber;
        String occurredAt;
        List<String> expectedRateIds;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("Warehouse fulfillment"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity"),
                    "code=FUL-HTTP-OTHER&name=Fulfillment+Entity+Two&currency=USD&_csrf="
                            + csrf(dashboard.body())).statusCode());

            HttpResponse<String> accounts = get(client, base.resolve("/crm/accounts"));
            HttpResponse<String> createdAccount = post(client, base.resolve("/crm/accounts/create"),
                    "reference=FUL-HTTP-CUSTOMER&name=Fulfillment+Acceptance+Customer"
                            + "&type=ORGANIZATION&customerIdentifier=FUL-HTTP-CUSTOMER&_csrf="
                            + csrf(accounts.body()));
            String customerId = idFromLocation(createdAccount, "/crm/accounts/");
            HttpResponse<String> customerPage = get(client, base.resolve("/crm/accounts/" + customerId));
            assertEquals(302, post(client, base.resolve("/crm/accounts/credit"),
                    "id=" + customerId + "&status=APPROVED&_csrf=" + csrf(customerPage.body())).statusCode());

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=FUL-HTTP&name=Fulfillment+Acceptance&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=FUL-HTTP&name=Fulfillment+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            HttpResponse<String> createdSku = post(client, base.resolve("/catalog/products"),
                    "sku=FUL-HTTP-1&name=Fulfillment+Acceptance+Pump&familyCode=FUL-HTTP"
                            + "&categoryCode=FUL-HTTP&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body()));
            String skuId = idFromLocation(createdSku, "/catalog/sku/");
            HttpResponse<String> skuPage = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books"),
                    "code=FUL-HTTP-BOOK&name=Fulfillment+Acceptance+Book&channel=B2C&currency=EUR"
                            + "&markupPercent=0&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            Matcher bookMatcher = Pattern.compile("Draft price book created \\(ID (\\d+)\\)\\.")
                    .matcher(pricingPage.body());
            assertTrue(bookMatcher.find(), pricingPage.body());
            String priceBookId = bookMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/pricing/books/item"),
                    "priceBookId=" + priceBookId + "&skuId=" + skuId + "&unitPrice=12.00"
                            + "&taxCategoryCode=STANDARD&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books/status"),
                    "id=" + priceBookId + "&status=ACTIVE&_csrf=" + csrf(pricingPage.body())).statusCode());

            HttpResponse<String> inventoryPage = get(client, base.resolve("/inventory"));
            assertEquals(302, post(client, base.resolve("/inventory/warehouses"),
                    "code=FUL-HTTP-WH&name=Fulfillment+Warehouse&_csrf="
                            + csrf(inventoryPage.body())).statusCode());
            inventoryPage = get(client, base.resolve("/inventory"));
            String warehouseId = optionId(inventoryPage.body(), "newBinWarehouse");
            assertEquals(302, post(client, base.resolve("/inventory/bins"),
                    "warehouseId=" + warehouseId + "&code=MAIN&name=Main+Bin&_csrf="
                            + csrf(inventoryPage.body())).statusCode());
            inventoryPage = get(client, base.resolve("/inventory"));
            String binId = optionId(inventoryPage.body(), "receiptBin");
            HttpResponse<String> createdReceipt = post(client, base.resolve("/inventory/receipts"),
                    "reference=FUL-HTTP-RCV&binId=" + binId + "&date=" + businessDate
                            + "&description=Fulfillment+opening+stock&skuId=" + skuId
                            + "&quantity=2&unitCode=EA&unitCost=4&_csrf=" + csrf(inventoryPage.body()));
            String receiptId = idFromLocation(createdReceipt, "/inventory/receipts/");
            HttpResponse<String> receiptPage = get(client, base.resolve("/inventory/receipts/" + receiptId));
            assertEquals(302, post(client, base.resolve("/inventory/receipts/" + receiptId + "/post"),
                    "_csrf=" + csrf(receiptPage.body())).statusCode());

            HttpResponse<String> salesPage = get(client, base.resolve("/sales"));
            HttpResponse<String> createdOrder = post(client, base.resolve("/sales/orders"),
                    "reference=FUL-HTTP-ORDER&accountId=" + customerId + "&priceBookId=" + priceBookId
                            + "&orderDate=" + businessDate + "&countryCode=DE&skuId=" + skuId + "&quantity=1"
                            + "&negotiatedUnitPrice=&negotiationReason=&skuId=&quantity="
                            + "&negotiatedUnitPrice=&negotiationReason=&skuId=&quantity="
                            + "&negotiatedUnitPrice=&negotiationReason=&_csrf=" + csrf(salesPage.body()));
            orderId = idFromLocation(createdOrder, "/sales/orders/");
            HttpResponse<String> orderPage = get(client, base.resolve("/sales/orders/" + orderId));
            assertEquals(302, post(client, base.resolve("/sales/orders/" + orderId + "/submit"),
                    "_csrf=" + csrf(orderPage.body())).statusCode());
            orderPage = get(client, base.resolve("/sales/orders/" + orderId));
            if (orderPage.body().contains("ON_HOLD")) {
                customerPage = get(client, base.resolve("/crm/accounts/" + customerId));
                assertEquals(302, post(client, base.resolve("/crm/accounts/credit"),
                        "id=" + customerId + "&status=APPROVED&_csrf=" + csrf(customerPage.body())).statusCode());
                orderPage = get(client, base.resolve("/sales/orders/" + orderId));
                assertEquals(302, post(client, base.resolve("/sales/orders/" + orderId + "/release-hold"),
                        "reason=Fulfillment+credit+approved&_csrf=" + csrf(orderPage.body())).statusCode());
            }
            orderPage = get(client, base.resolve("/sales/orders/" + orderId));
            assertTrue(orderPage.body().contains("Open"), orderPage.body());
            assertEquals(302, post(client, base.resolve("/sales/orders/" + orderId + "/lines/1/reserve"),
                    "requestKey=FUL-HTTP-RSV&quantity=1&_csrf=" + csrf(orderPage.body())).statusCode());
            orderPage = get(client, base.resolve("/sales/orders/" + orderId));
            assertOrderLineQuantities(orderPage.body(), 1, "1.000000 EA", "1.000000 EA", "0.000000 EA", "0.000000 EA");

            HttpResponse<String> fulfillmentPage = get(client, base.resolve("/fulfillment"));
            Matcher reservationMatcher = Pattern.compile("name=\"reservationIds\"[^>]*value=\"(\\d+)\"")
                    .matcher(fulfillmentPage.body());
            assertTrue(reservationMatcher.find(), fulfillmentPage.body());
            String reservationId = reservationMatcher.group(1);
            String waveBody = "reference=FUL-HTTP-WAVE&salesOrderId=" + orderId + "&reservationIds="
                    + reservationId + "&_csrf=" + csrf(fulfillmentPage.body());
            HttpResponse<String> createdWave = post(client, base.resolve("/fulfillment/waves"), waveBody);
            String waveId = idFromLocation(createdWave, "/fulfillment/waves/");
            HttpResponse<String> duplicateWave = post(client, base.resolve("/fulfillment/waves"), waveBody);
            assertEquals("/fulfillment/waves/" + waveId,
                    URI.create(duplicateWave.headers().firstValue("location").orElseThrow()).getPath());
            HttpResponse<String> wavePage = get(client, base.resolve("/fulfillment/waves/" + waveId));
            assertEquals(302, post(client, base.resolve("/fulfillment/waves/" + waveId + "/release"),
                    "_csrf=" + csrf(wavePage.body())).statusCode());
            wavePage = get(client, base.resolve("/fulfillment/waves/" + waveId));

            String destination = "recipient=Fulfillment+Customer&address=1+Main+Street&city=Berlin"
                    + "&postalCode=10115&countryCode=DE";
            HttpResponse<String> prematureShipment = post(client, base.resolve("/fulfillment/shipments"),
                    "reference=FUL-HTTP-SHIP&waveId=" + waveId + "&" + destination
                            + "&_csrf=" + csrf(wavePage.body()));
            assertEquals(302, prematureShipment.statusCode());
            assertEquals("/fulfillment/waves/" + waveId,
                    URI.create(prematureShipment.headers().firstValue("location").orElseThrow()).getPath());
            wavePage = get(client, base.resolve("/fulfillment/waves/" + waveId));
            assertTrue(wavePage.body().contains("Only a fully picked wave can be packed."), wavePage.body());
            assertTrue(wavePage.body().contains("OPEN"), wavePage.body());
            assertEquals(302, post(client, base.resolve("/fulfillment/waves/" + waveId + "/pick/1"),
                    "quantity=1&_csrf=" + csrf(wavePage.body())).statusCode());
            wavePage = get(client, base.resolve("/fulfillment/waves/" + waveId));
            HttpResponse<String> createdShipment = post(client, base.resolve("/fulfillment/shipments"),
                    "reference=" + shipmentReference + "&waveId=" + waveId + "&" + destination
                            + "&_csrf=" + csrf(wavePage.body()));
            shipmentId = idFromLocation(createdShipment, "/fulfillment/shipments/");
            HttpResponse<String> duplicateShipment = post(client, base.resolve("/fulfillment/shipments"),
                    "reference=" + shipmentReference + "&waveId=" + waveId + "&" + destination
                            + "&_csrf=" + csrf(wavePage.body()));
            assertEquals("/fulfillment/shipments/" + shipmentId,
                    URI.create(duplicateShipment.headers().firstValue("location").orElseThrow()).getPath());

            HttpResponse<String> shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/parcels"),
                    "reference=FUL-HTTP-BAD-PARCEL&packaging=Carton&weightKg=0&lengthCm=10&widthCm=10"
                            + "&heightCm=10&_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertTrue(shipmentPage.body().contains("No parcels have been created."), shipmentPage.body());
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/parcels"),
                    "reference=FUL-HTTP-PARCEL&packaging=Carton&weightKg=1&lengthCm=10&widthCm=10"
                            + "&heightCm=10&_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            Matcher parcelMatcher = Pattern.compile("action=\"/fulfillment/shipments/" + shipmentId
                    + "/parcels/(\\d+)/lines\"").matcher(shipmentPage.body());
            assertTrue(parcelMatcher.find(), shipmentPage.body());
            String parcelId = parcelMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId
                            + "/parcels/" + parcelId + "/lines"),
                    "waveLineNumber=1&quantity=2&_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertTrue(shipmentPage.body().contains("No picked quantity assigned."), shipmentPage.body());
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId
                            + "/parcels/" + parcelId + "/lines"),
                    "waveLineNumber=1&quantity=1&_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/rates"),
                    "requestKey=" + rateRequestKey + "&_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            expectedRateIds = rateIds(shipmentPage.body());
            assertTrue(expectedRateIds.size() >= 2, shipmentPage.body());
            assertTrue(shipmentPage.body().contains("5.05 EUR"), shipmentPage.body());
            selectedRateId = rateId(shipmentPage.body(), "LocalCourier", "Ground");
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/rates/select"),
                    "rateId=" + selectedRateId + "&_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertTrue(shipmentPage.body().contains("Selected"), shipmentPage.body());
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/confirm"),
                    "_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertCurrentShipmentStatus(shipmentPage.body(), "PACKING");
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> restarted = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(restarted.body())).statusCode());
            HttpResponse<String> dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(dashboard.body())).statusCode());
            assertEquals(404, get(client, base.resolve("/fulfillment/shipments/" + shipmentId)).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=1&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertEquals(200, shipmentPage.statusCode());
            assertCurrentShipmentStatus(shipmentPage.body(), "PACKING");
            assertTrue(shipmentPage.body().contains("5.05 EUR"), shipmentPage.body());
            assertTrue(shipmentPage.body().contains("Selected"), shipmentPage.body());
            assertEquals(expectedRateIds, rateIds(shipmentPage.body()));
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/rates"),
                    "requestKey=" + rateRequestKey + "&_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertEquals(expectedRateIds, rateIds(shipmentPage.body()));

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/packed"),
                    "_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertCurrentShipmentStatus(shipmentPage.body(), "PACKING");
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/packed"),
                    "_csrf=" + csrf(shipmentPage.body())).statusCode());
            assertEquals(200, get(client, base.resolve("/fulfillment/packing-slips/" + shipmentId)).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertCurrentShipmentStatus(shipmentPage.body(), "PACKED");
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/confirm"),
                    "_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertCurrentShipmentStatus(shipmentPage.body(), "CONFIRMED");
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/confirm"),
                    "_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertCurrentShipmentStatus(shipmentPage.body(), "CONFIRMED");
            HttpResponse<String> orderPage = get(client, base.resolve("/sales/orders/" + orderId));
            assertOrderLineQuantities(orderPage.body(), 1, "1.000000 EA", "0.000000 EA", "1.000000 EA", "0.000000 EA");
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/dispatch"),
                    "_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertCurrentShipmentStatus(shipmentPage.body(), "IN_TRANSIT");
            Matcher trackingMatcher = Pattern.compile("Local tracking number: ([^<]+)")
                    .matcher(shipmentPage.body());
            assertTrue(trackingMatcher.find(), shipmentPage.body());
            trackingNumber = trackingMatcher.group(1);
            Matcher timeMatcher = Pattern.compile("name=\"occurredAt\"[^>]*value=\"([^\"]+)\"")
                    .matcher(shipmentPage.body());
            assertTrue(timeMatcher.find(), shipmentPage.body());
            occurredAt = timeMatcher.group(1);
            String trackingBody = "carrierEventId=" + eventKey + "&type=IN_TRANSIT&occurredAt="
                    + URLEncoder.encode(occurredAt, StandardCharsets.UTF_8) + "&detail="
                    + URLEncoder.encode(eventDetail, StandardCharsets.UTF_8)
                    + "&recipientName=&proofReference=&_csrf=" + csrf(shipmentPage.body());
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/tracking"),
                    trackingBody).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/tracking"),
                    trackingBody.substring(0, trackingBody.lastIndexOf("_csrf="))
                            + "_csrf=" + csrf(shipmentPage.body())).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertTrue(shipmentPage.body().contains(eventDetail), shipmentPage.body());
            String invalidDelivery = "carrierEventId=FUL-HTTP-DELIVERY&type=DELIVERED&occurredAt="
                    + URLEncoder.encode(occurredAt, StandardCharsets.UTF_8)
                    + "&detail=Missing+delivery+proof&recipientName=&proofReference=&_csrf="
                    + csrf(shipmentPage.body());
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/tracking"),
                    invalidDelivery).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertCurrentShipmentStatus(shipmentPage.body(), "IN_TRANSIT");
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> restarted = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(restarted.body())).statusCode());
            HttpResponse<String> dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=1&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            assertCurrentShipmentStatus(shipmentPage.body(), "IN_TRANSIT");
            assertTrue(shipmentPage.body().contains(trackingNumber), shipmentPage.body());
            Matcher eventSection = Pattern.compile("(?s)<section[^>]*><h2[^>]*>Tracking events</h2>(.*?)</section>")
                    .matcher(shipmentPage.body());
            assertTrue(eventSection.find(), shipmentPage.body());
            Matcher persistedEvent = Pattern.compile(Pattern.quote(eventDetail)).matcher(eventSection.group(1));
            assertTrue(persistedEvent.find(), eventSection.group(1));
            assertFalse(persistedEvent.find(), "Exact tracking retry must not persist another event.");
            String trackingBody = "carrierEventId=" + eventKey + "&type=IN_TRANSIT&occurredAt="
                    + URLEncoder.encode(occurredAt, StandardCharsets.UTF_8) + "&detail="
                    + URLEncoder.encode(eventDetail, StandardCharsets.UTF_8)
                    + "&recipientName=&proofReference=&_csrf=" + csrf(shipmentPage.body());
            assertEquals(302, post(client, base.resolve("/fulfillment/shipments/" + shipmentId + "/tracking"),
                    trackingBody).statusCode());
            shipmentPage = get(client, base.resolve("/fulfillment/shipments/" + shipmentId));
            eventSection = Pattern.compile("(?s)<section[^>]*><h2[^>]*>Tracking events</h2>(.*?)</section>")
                    .matcher(shipmentPage.body());
            assertTrue(eventSection.find(), shipmentPage.body());
            persistedEvent = Pattern.compile(Pattern.quote(eventDetail)).matcher(eventSection.group(1));
            assertTrue(persistedEvent.find(), eventSection.group(1));
            assertFalse(persistedEvent.find(), "Restarted exact retry must not add another tracking event.");
            HttpResponse<String> persistedOrder = get(client, base.resolve("/sales/orders/" + orderId));
            assertOrderLineQuantities(persistedOrder.body(), 1, "1.000000 EA", "0.000000 EA", "1.000000 EA",
                    "0.000000 EA");
            assertTrue(get(client, base.resolve("/fulfillment?text=" + trackingNumber)).body()
                    .contains(shipmentReference));
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises subscription pricing, catch-up, usage retry and preview persistence in the named distribution.
     *
     * @throws Exception if the module-path server or HTTP checks fail
     */
    @Test
    void subscriptionRenewalsCatchUpAndPersistWithoutPostingInvoices() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder()
                .cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        Path log = temporary.resolve("subscriptions-server.log");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate startsOn = today.minusMonths(2).withDayOfMonth(1);
        Process server = start(port, log);
        String contractId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            HttpResponse<String> initialWorkbench = get(client, base.resolve("/subscriptions"));
            assertEquals(200, initialWorkbench.statusCode(),
                    initialWorkbench.body() + System.lineSeparator() + Files.readString(log));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> accounts = get(client, base.resolve("/crm/accounts"));
            HttpResponse<String> customer = post(client, base.resolve("/crm/accounts/create"),
                    "reference=SUB-ACCEPT-CUSTOMER&name=Subscription+Acceptance+Customer"
                            + "&type=ORGANIZATION&customerIdentifier=SUB-ACCEPT-CUST&_csrf="
                            + csrf(accounts.body()));
            assertEquals(302, customer.statusCode());
            Matcher customerMatcher = Pattern.compile("/crm/accounts/(\\d+)$")
                    .matcher(base.resolve(customer.headers()
                            .firstValue("location")
                            .orElseThrow()).getPath());
            assertTrue(customerMatcher.find());
            String accountId = customerMatcher.group(1);

            HttpResponse<String> workbench = get(client, base.resolve("/subscriptions"));
            assertEquals(302, post(client, base.resolve("/subscriptions/plans"),
                    "code=SUB-ACCEPT&name=Subscription+Acceptance&monthlyFee=31.00&currency=EUR"
                            + "&includedUnits=10&feePerUnit=2.50&minimumCommitment=0&_csrf="
                            + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions"));
            Matcher planRow = Pattern.compile("Create immutable plan")
                    .matcher(workbench.body());
            assertTrue(planRow.find(), workbench.body());
            Matcher planIdMatcher = Pattern.compile("(?s)name=\"planId\"[^>]*>.*?<option value=\"(\\d+)\"")
                    .matcher(workbench.body());
            assertTrue(planIdMatcher.find(), workbench.body());
            String planId = planIdMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/subscriptions/plans"),
                    "code=SUB-ACCEPT-PLUS&name=Subscription+Acceptance+Plus&monthlyFee=40.00"
                            + "&currency=EUR&includedUnits=10&feePerUnit=2.50&minimumCommitment=0&_csrf="
                            + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?planText=SUB-ACCEPT-PLUS"));
            Matcher nextPlanMatcher = Pattern.compile("(?s)name=\"planId\"[^>]*>.*?<option value=\"(\\d+)\"")
                    .matcher(workbench.body());
            assertTrue(nextPlanMatcher.find(), workbench.body());
            String nextPlanId = nextPlanMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts"),
                    "reference=SUB-ACCEPT-REF&accountId=" + accountId + "&planId=" + planId
                            + "&startsOn=" + startsOn + "&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions"));
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts"),
                    "reference=SUB-ACCEPT-REF&accountId=" + accountId + "&planId=" + planId
                            + "&startsOn=" + startsOn + "&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(400, get(client, base.resolve("/subscriptions?page=-1")).statusCode());
            Matcher contractMatcher = Pattern.compile("name=\"contractId\" value=\"(\\d+)\"")
                    .matcher(workbench.body());
            assertTrue(contractMatcher.find(), workbench.body());
            contractId = contractMatcher.group(1);

            String usageBody = "contractId=" + contractId + "&periodStart=" + startsOn
                    + "&sourceKey=SUB-ACCEPT-METER-001&quantity=12&recordedOn=" + today
                    + "&_csrf=" + csrf(workbench.body());
            assertEquals(302, post(client, base.resolve("/subscriptions/usage"), usageBody).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(302, post(client, base.resolve("/subscriptions/usage"),
                    usageBody.substring(0, usageBody.lastIndexOf("_csrf="))
                            + "_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(302, post(client, base.resolve("/subscriptions/renewals/preview"),
                    "throughDate=" + today + "&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertTrue(workbench.body()
                    .contains("36.00 EUR"), workbench.body());
            assertTrue(workbench.body().contains("PREVIEW"), workbench.body());
            assertTrue(workbench.body()
                    .contains("No invoice was posted."), workbench.body());
            assertTrue(workbench.body()
                    .contains("Subscription renewal preview ready"), workbench.body());
            assertEquals(302, post(client, base.resolve("/subscriptions/renewals/preview"),
                    "throughDate=" + today + "&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertTrue(workbench.body()
                    .contains("0 new renewal preview(s) created."), workbench.body());
            LocalDate nextDue = startsOn.plusMonths(1);
            while (!nextDue.isAfter(today)) {
                nextDue = nextDue.plusMonths(1);
            }
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts/plan"),
                    "contractId=" + contractId + "&planId=" + nextPlanId + "&effectiveOn="
                            + today.minusDays(1) + "&reason=Retroactive&_csrf=" + csrf(workbench.body()))
                    .statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertTrue(workbench.body().contains("Plan changes cannot be retroactive"), workbench.body());
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts/plan"),
                    "contractId=" + contractId + "&planId=" + nextPlanId + "&effectiveOn="
                            + today + "&reason=Customer+upgrade&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts/plan"),
                    "contractId=" + contractId + "&planId=" + nextPlanId + "&effectiveOn="
                            + today + "&reason=Customer+upgrade&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts/plan"),
                    "contractId=" + contractId + "&planId=" + nextPlanId + "&effectiveOn="
                            + nextDue + "&reason=Customer+upgrade&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts/plan"),
                    "contractId=" + contractId + "&planId=" + nextPlanId + "&effectiveOn="
                            + nextDue + "&reason=Customer+upgrade&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts/cancel"),
                    "contractId=" + contractId + "&effectiveOn=" + today
                            + "&reason=Customer+requested&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertTrue(workbench.body()
                    .contains("CANCELLED"), workbench.body());
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts/cancel"),
                    "contractId=" + contractId + "&effectiveOn=" + today
                            + "&reason=Customer+requested&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(302, post(client, base.resolve("/subscriptions/renewals/preview"),
                    "throughDate=" + today + "&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            LocalDate activeStart = startsOn.plusMonths(1);
            while (!activeStart.plusMonths(1).isAfter(today)) {
                activeStart = activeStart.plusMonths(1);
            }
            long activeDays = ChronoUnit.DAYS.between(activeStart, today) + 1;
            long oldRateDays = ChronoUnit.DAYS.between(activeStart, today);
            long fullDays = ChronoUnit.DAYS.between(activeStart, activeStart.plusMonths(1));
            String prorated = new java.math.BigDecimal("31.00")
                    .multiply(java.math.BigDecimal.valueOf(oldRateDays))
                    .add(new java.math.BigDecimal("40.00")
                            .multiply(java.math.BigDecimal.valueOf(activeDays - oldRateDays)))
                    .divide(java.math.BigDecimal.valueOf(fullDays), 2, java.math.RoundingMode.HALF_UP)
                    .toPlainString();
            assertTrue(workbench.body()
                    .contains(prorated + " EUR"), workbench.body());
            HttpResponse<String> timeline = get(client, base.resolve("/subscriptions/contracts/" + contractId));
            assertEquals(200, timeline.statusCode());
            assertTrue(timeline.body()
                    .contains("SUB-ACCEPT-METER-001"), timeline.body());
            assertTrue(timeline.body()
                    .contains("Customer requested"), timeline.body());
            assertTrue(timeline.body()
                    .contains("SUB-ACCEPT-PLUS"), timeline.body());
            assertTrue(timeline.body().contains("31.00 EUR"), timeline.body());
            assertTrue(timeline.body().contains("40.00 EUR"), timeline.body());
            assertTrue(timeline.body().contains("Plan change effective " + today), timeline.body());
            assertTrue(timeline.body().contains("Customer upgrade"), timeline.body());

            workbench = get(client, base.resolve("/subscriptions"));
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts"),
                    "reference=SUB-ACCEPT-LEAP&accountId=" + accountId + "&planId=" + planId
                            + "&startsOn=2024-01-31&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions"));
            assertEquals(302, post(client, base.resolve("/subscriptions/renewals/preview"),
                    "throughDate=2024-03-31&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-LEAP"));
            assertTrue(workbench.body()
                    .contains("2 new renewal preview(s) created."), workbench.body());
            assertTrue(workbench.body()
                    .contains("2024-02-29"), workbench.body());
            assertTrue(workbench.body()
                    .contains("2024-03-31"), workbench.body());

            workbench = get(client, base.resolve("/subscriptions"));
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts"),
                    "reference=SUB-ACCEPT-SCHEDULED&accountId=" + accountId + "&planId=" + planId
                            + "&startsOn=" + today + "&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-SCHEDULED"));
            Matcher scheduledIdMatcher = Pattern.compile("name=\"contractId\" value=\"(\\d+)\"")
                    .matcher(workbench.body());
            assertTrue(scheduledIdMatcher.find(), workbench.body());
            String scheduledId = scheduledIdMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts/cancel"),
                    "contractId=" + scheduledId + "&effectiveOn=" + today.plusDays(1)
                            + "&reason=Future+end&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-SCHEDULED"));
            assertTrue(workbench.body()
                    .contains("CANCELLATION_SCHEDULED"), workbench.body());
            assertEquals(302, post(client, base.resolve("/subscriptions/usage"),
                    "contractId=" + scheduledId + "&periodStart=" + today
                            + "&sourceKey=SUB-ACCEPT-SCHEDULED-METER&quantity=1&recordedOn=" + today
                            + "&_csrf=" + csrf(workbench.body())).statusCode());

            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(200, workbench.statusCode(), workbench.body());
            assertFalse(workbench.body().contains("Create billing previews"));
            assertEquals(302, post(client, base.resolve("/subscriptions/renewals/preview"),
                    "throughDate=" + today + "&_csrf=" + csrf(get(client, base).body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertTrue(workbench.body()
                    .contains("Administrator persona required"));
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            awaitServer(client, base, server);
            HttpResponse<String> persisted = get(client, base.resolve("/subscriptions?text=SUB-ACCEPT-REF"));
            assertEquals(200, persisted.statusCode());
            assertTrue(persisted.body().contains("SUB-ACCEPT-REF"));
            assertTrue(persisted.body().contains("36.00 EUR"));
        } finally {
            stop(server);
        }
    }

    /** Exercises an opt-in EUR 36 preview without mutating another entity's due contract.
     * @throws Exception if the module-path server or HTTP exchange fails
     */
    @Test
    void subscriptionTeachingPreviewIsEntityIsolatedAndRepeatableAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("subscription-teaching-server.log");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate startsOn = today.minusMonths(2).withDayOfMonth(1);
        String teachingEntityId;
        String teachingContractId;
        String unrelatedContractId;
        String unrelatedNextBilling;
        String unrelatedHistory;
        Process server = start(port, log);
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> accounts = get(client, base.resolve("/crm/accounts"));
            HttpResponse<String> unrelatedCustomer = post(client, base.resolve("/crm/accounts/create"),
                    "reference=SUB-UNRELATED-CUSTOMER&name=Unrelated+Subscription+Customer"
                            + "&type=ORGANIZATION&customerIdentifier=SUB-UNRELATED-CUST&_csrf="
                            + csrf(accounts.body()));
            assertEquals(302, unrelatedCustomer.statusCode());
            String unrelatedAccountId = idFromLocation(unrelatedCustomer, "/crm/accounts/");

            HttpResponse<String> workbench = get(client, base.resolve("/subscriptions"));
            assertEquals(302, post(client, base.resolve("/subscriptions/plans"),
                    "code=SUB-UNRELATED-PLAN&name=Unrelated+Subscription+Plan&monthlyFee=10.00"
                            + "&currency=EUR&includedUnits=10&feePerUnit=2.50&minimumCommitment=0&_csrf="
                            + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions"));
            Matcher unrelatedPlanMatcher = Pattern.compile("(?s)name=\"planId\"[^>]*>.*?<option value=\"(\\d+)\"")
                    .matcher(workbench.body());
            assertTrue(unrelatedPlanMatcher.find(), workbench.body());
            String unrelatedPlanId = unrelatedPlanMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts"),
                    "reference=SUB-UNRELATED-REF&accountId=" + unrelatedAccountId + "&planId="
                            + unrelatedPlanId + "&startsOn=" + startsOn + "&_csrf="
                            + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-UNRELATED-REF"));
            Matcher unrelatedContractMatcher = Pattern.compile("name=\"contractId\" value=\"(\\d+)\"")
                    .matcher(workbench.body());
            assertTrue(unrelatedContractMatcher.find(), workbench.body());
            assertFalse(persistedPreviewSection(workbench.body()).contains("SUB-UNRELATED-REF"),
                    workbench.body());
            unrelatedContractId = unrelatedContractMatcher.group(1);
            HttpResponse<String> unrelatedTimeline = get(client,
                    base.resolve("/subscriptions/contracts/" + unrelatedContractId));
            assertEquals(200, unrelatedTimeline.statusCode());
            assertEquals("ACTIVE", contractField(unrelatedTimeline.body(), "Status"));
            unrelatedNextBilling = contractField(unrelatedTimeline.body(), "Next billing");
            assertFalse(LocalDate.parse(unrelatedNextBilling).isAfter(today), unrelatedTimeline.body());
            unrelatedHistory = lifecycleHistory(unrelatedTimeline.body());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity"),
                    "code=SUB-ACCEPT-ISO&name=Subscription+Acceptance+Entity&currency=EUR&_csrf="
                            + csrf(dashboard.body())).statusCode());
            HttpResponse<String> entitySearch = get(client,
                    base.resolve("/entities/search?text=SUB-ACCEPT-ISO"));
            Matcher teachingEntityMatcher = Pattern.compile("name=\"id\" value=\"(\\d+)\"")
                    .matcher(entitySearch.body());
            assertTrue(teachingEntityMatcher.find(), entitySearch.body());
            teachingEntityId = teachingEntityMatcher.group(1);
            assertNotEquals("1", teachingEntityId);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=" + teachingEntityId + "&_csrf=" + csrf(entitySearch.body())).statusCode());
            dashboard = get(client, base);
            assertTrue(dashboard.body().contains("Subscription Acceptance Entity"), dashboard.body());

            accounts = get(client, base.resolve("/crm/accounts"));
            HttpResponse<String> customer = post(client, base.resolve("/crm/accounts/create"),
                    "reference=SUB-TEACH-CUSTOMER&name=Metered+Teaching+Customer"
                            + "&type=ORGANIZATION&customerIdentifier=SUB-TEACH-CUST&_csrf="
                            + csrf(accounts.body()));
            assertEquals(302, customer.statusCode());
            String accountId = idFromLocation(customer, "/crm/accounts/");

            workbench = get(client, base.resolve("/subscriptions"));
            assertEquals(302, post(client, base.resolve("/subscriptions/plans"),
                    "code=SUB-TEACH-PLAN&name=Metered+Teaching+Plan&monthlyFee=31.00&currency=EUR"
                            + "&includedUnits=10&feePerUnit=2.50&minimumCommitment=0&_csrf="
                            + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions"));
            Matcher teachingPlanMatcher = Pattern.compile("(?s)name=\"planId\"[^>]*>.*?<option value=\"(\\d+)\"")
                    .matcher(workbench.body());
            assertTrue(teachingPlanMatcher.find(), workbench.body());
            String teachingPlanId = teachingPlanMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts"),
                    "reference=SUB-TEACH-CONTRACT&accountId=" + accountId + "&planId="
                            + teachingPlanId + "&startsOn=" + startsOn + "&_csrf="
                            + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions"));
            assertEquals(302, post(client, base.resolve("/subscriptions/contracts"),
                    "reference=SUB-TEACH-CONTRACT&accountId=" + accountId + "&planId="
                            + teachingPlanId + "&startsOn=" + startsOn + "&_csrf="
                            + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-TEACH-CONTRACT"));
            Matcher teachingContractMatcher = Pattern.compile("name=\"contractId\" value=\"(\\d+)\"")
                    .matcher(workbench.body());
            assertTrue(teachingContractMatcher.find(), workbench.body());
            teachingContractId = teachingContractMatcher.group(1);

            String usageBody = "contractId=" + teachingContractId + "&periodStart=" + startsOn
                    + "&sourceKey=SUB-TEACH-METER-001&quantity=12&recordedOn=" + today
                    + "&_csrf=" + csrf(workbench.body());
            assertEquals(302, post(client, base.resolve("/subscriptions/usage"), usageBody).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-TEACH-CONTRACT"));
            assertEquals(302, post(client, base.resolve("/subscriptions/usage"),
                    usageBody.substring(0, usageBody.lastIndexOf("_csrf="))
                            + "_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-TEACH-CONTRACT"));
            assertNoInvoicesInCurrentEntity(client, base);
            assertEquals(302, post(client, base.resolve("/subscriptions/renewals/preview"),
                    "throughDate=" + today + "&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-TEACH-CONTRACT"));
            String teachingPreviews = persistedPreviewSection(workbench.body());
            assertTrue(teachingPreviews.contains("SUB-TEACH-CONTRACT"), teachingPreviews);
            assertTrue(teachingPreviews.contains("36.00 EUR"), teachingPreviews);
            assertTrue(teachingPreviews.contains("PREVIEW"), teachingPreviews);
            assertTrue(workbench.body().contains("No invoice was posted."), workbench.body());
            assertNoInvoicesInCurrentEntity(client, base);
            assertEquals(302, post(client, base.resolve("/subscriptions/renewals/preview"),
                    "throughDate=" + today + "&_csrf=" + csrf(workbench.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-TEACH-CONTRACT"));
            assertTrue(workbench.body().contains("0 new renewal preview(s) created."), workbench.body());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=1&_csrf=" + csrf(dashboard.body())).statusCode());
            workbench = get(client, base.resolve("/subscriptions?text=SUB-UNRELATED-REF"));
            HttpResponse<String> unrelatedAfterPreview = get(client,
                    base.resolve("/subscriptions/contracts/" + unrelatedContractId));
            assertEquals(200, unrelatedAfterPreview.statusCode());
            assertEquals("ACTIVE", contractField(unrelatedAfterPreview.body(), "Status"));
            assertEquals(unrelatedNextBilling, contractField(unrelatedAfterPreview.body(), "Next billing"));
            assertEquals(unrelatedHistory, lifecycleHistory(unrelatedAfterPreview.body()));
            assertFalse(persistedPreviewSection(workbench.body()).contains("SUB-UNRELATED-REF"), workbench.body());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=" + teachingEntityId + "&_csrf=" + csrf(dashboard.body())).statusCode());
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=" + teachingEntityId + "&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> persisted = get(client,
                    base.resolve("/subscriptions?text=SUB-TEACH-CONTRACT"));
            String persistedPreviews = persistedPreviewSection(persisted.body());
            assertTrue(persistedPreviews.contains("36.00 EUR"), persistedPreviews);
            assertTrue(persistedPreviews.contains("PREVIEW"), persistedPreviews);
            assertNoInvoicesInCurrentEntity(client, base);
            assertEquals(302, post(client, base.resolve("/subscriptions/usage"),
                    "contractId=" + teachingContractId + "&periodStart=" + startsOn
                            + "&sourceKey=SUB-TEACH-METER-001&quantity=12&recordedOn=" + today
                            + "&_csrf=" + csrf(persisted.body())).statusCode());
            persisted = get(client, base.resolve("/subscriptions?text=SUB-TEACH-CONTRACT"));
            assertEquals(302, post(client, base.resolve("/subscriptions/renewals/preview"),
                    "throughDate=" + today + "&_csrf=" + csrf(persisted.body())).statusCode());
            persisted = get(client, base.resolve("/subscriptions?text=SUB-TEACH-CONTRACT"));
            assertTrue(persisted.body().contains("0 new renewal preview(s) created."), persisted.body());
            assertTrue(persistedPreviewSection(persisted.body()).contains("36.00 EUR"), persisted.body());
            assertNoInvoicesInCurrentEntity(client, base);

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=1&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> workbench = get(client,
                    base.resolve("/subscriptions?text=SUB-UNRELATED-REF"));
            HttpResponse<String> unrelatedAfterRestart = get(client,
                    base.resolve("/subscriptions/contracts/" + unrelatedContractId));
            assertEquals("ACTIVE", contractField(unrelatedAfterRestart.body(), "Status"));
            assertEquals(unrelatedNextBilling, contractField(unrelatedAfterRestart.body(), "Next billing"));
            assertEquals(unrelatedHistory, lifecycleHistory(unrelatedAfterRestart.body()));
            assertFalse(persistedPreviewSection(workbench.body()).contains("SUB-UNRELATED-REF"), workbench.body());
        } finally {
            stop(server);
        }
    }

    /** Verifies durable non-posting behavior through the current entity's public invoice search. */
    private static void assertNoInvoicesInCurrentEntity(HttpClient client, URI base) throws Exception {
        HttpResponse<String> invoices = get(client, base.resolve("/receivables"));
        assertEquals(200, invoices.statusCode(), invoices.body());
        assertFalse(invoices.body().contains("class=\"alert alert-danger\""), invoices.body());
        assertFalse(Pattern.compile("href=\"/receivables/invoices/\\d+\"")
                .matcher(invoices.body()).find(), invoices.body());
    }

    /**
     * Audits platform entity isolation, viewer membership, notification ownership and restart persistence.
     * @throws Exception if the child process or HTTP exchange fails
     */
    @Test
    void platformEntityIsolationPersistsAcrossRetryAndRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("platform-isolation-server.log");
        Process server = start(port, log);
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/notifications"),
                    "recipient=viewer&message=ENTITY-ONE-NOTICE&_csrf="
                            + csrf(dashboard.body())).statusCode());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity"),
                    "code=QA-ENTITY-2&name=QA+Entity+Two&currency=EUR&_csrf="
                            + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(dashboard.body())).statusCode());

            dashboard = get(client, base);
            assertTrue(dashboard.body().contains("QA Entity Two"));
            assertTrue(dashboard.body().contains("Viewer access: granted"));
            assertEquals(302, post(client, base.resolve("/locations"),
                    "code=QA2-LOC&name=QA2+Location&_csrf="
                            + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/notifications"),
                    "recipient=viewer&message=ENTITY-TWO-NOTICE&_csrf="
                            + csrf(dashboard.body())).statusCode());

            dashboard = get(client, base);
            // PL-022 auto-grants the original viewer; this scenario explicitly revokes that membership.
            assertEquals(302, post(client, base.resolve("/entity/viewer-access"),
                    "allowed=false&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertTrue(dashboard.body().contains("Viewer access: revoked"));

            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> viewerDashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(viewerDashboard.body())).statusCode());
            viewerDashboard = get(client, base);
            assertTrue(viewerDashboard.body().contains("KitchenSink Europe Ltd. (EUR)"),
                    viewerDashboard.body());
            assertFalse(viewerDashboard.body().contains("QA Entity Two"),
                    viewerDashboard.body());
            HttpResponse<String> revokedEntityTwoLocations =
                    get(client, base.resolve("/locations/search?text=QA2-LOC"));
            assertTrue(revokedEntityTwoLocations.body().contains("No matching locations."),
                    revokedEntityTwoLocations.body());

            HttpResponse<String> entityOneNotifications =
                    get(client, base.resolve("/notifications?text=ENTITY-ONE"));
            assertTrue(entityOneNotifications.body().contains("ENTITY-ONE-NOTICE"), entityOneNotifications.body());
            HttpResponse<String> entityTwoNotifications =
                    get(client, base.resolve("/notifications?text=ENTITY-TWO"));
            assertTrue(entityTwoNotifications.body().contains("No matching notifications."),
                    entityTwoNotifications.body());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/viewer-access"),
                    "allowed=true&_csrf=" + csrf(dashboard.body())).statusCode());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            viewerDashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(viewerDashboard.body())).statusCode());

            viewerDashboard = get(client, base);
            assertTrue(viewerDashboard.body().contains("QA Entity Two"),
                    viewerDashboard.body());
            HttpResponse<String> entityTwoLocations =
                    get(client, base.resolve("/locations/search?text=QA2-LOC"));
            assertTrue(entityTwoLocations.body().contains("QA2-LOC - QA2 Location ACTIVE"),
                    entityTwoLocations.body());
            entityTwoNotifications =
                    get(client, base.resolve("/notifications?text=ENTITY-TWO"));
            assertTrue(entityTwoNotifications.body().contains("ENTITY-TWO-NOTICE"),
                    entityTwoNotifications.body());
            Matcher notificationId = Pattern.compile("name=\"id\" value=\"(\\d+)\"")
                    .matcher(entityTwoNotifications.body());
            assertTrue(notificationId.find(), entityTwoNotifications.body());
            String id = notificationId.group(1);
            for (int i = 0; i < 2; i++) {
                assertEquals(302, post(client, base.resolve("/notifications/read"),
                        "id=" + id + "&_csrf=" + csrf(entityTwoNotifications.body())).statusCode());
            }
            HttpResponse<String> readNotifications =
                    get(client, base.resolve("/notifications?text=ENTITY-TWO&readStatus=READ"));
            assertTrue(readNotifications.body().contains("ENTITY-TWO-NOTICE"),
                    readNotifications.body());
            assertTrue(readNotifications.body().contains("(read)"),
                    readNotifications.body());
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> restarted = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(restarted.body())).statusCode());
            restarted = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(restarted.body())).statusCode());
            restarted = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(restarted.body())).statusCode());
            HttpResponse<String> viewer = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(viewer.body())).statusCode());

            viewer = get(client, base);
            assertTrue(viewer.body().contains("QA Entity Two"),
                    viewer.body());
            HttpResponse<String> readNotifications =
                    get(client, base.resolve("/notifications?text=ENTITY-TWO&readStatus=READ"));
            assertTrue(readNotifications.body().contains("ENTITY-TWO-NOTICE"),
                    readNotifications.body());
            assertTrue(readNotifications.body().contains("(read)"),
                    readNotifications.body());

            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=1&_csrf=" + csrf(viewer.body())).statusCode());
            HttpResponse<String> entityOne = get(client, base);
            assertTrue(entityOne.body().contains("KitchenSink Europe Ltd."),
                    entityOne.body());
            assertTrue(entityOne.body().contains("Selected: <strong>KitchenSink Europe Ltd. (EUR)</strong>"),
                    entityOne.body());
            HttpResponse<String> entityOneNotifications =
                    get(client, base.resolve("/notifications?text=ENTITY-ONE"));
            assertTrue(entityOneNotifications.body().contains("ENTITY-ONE-NOTICE"),
                    entityOneNotifications.body());
            HttpResponse<String> foreignNotifications =
                    get(client, base.resolve("/notifications?text=ENTITY-TWO"));
            assertTrue(foreignNotifications.body().contains("No matching notifications."),
                    foreignNotifications.body());
        } finally {
            stop(server);
        }
    }

    /**
     * Checks HTTP, CSRF, session roles, audit, Bootstrap and restart persistence.
     * @throws Exception if the child process or HTTP exchange fails
     */
    @Test
    void localWorkflowPersistsAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("server.log");
        Process server = start(port, log);
        long sampleEntity;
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
            search = get(client, base.resolve("/audit?text=Batch&actorText=ADMIN"));
            assertTrue(search.body().contains("Batch 10"));
            assertTrue(search.body().contains("actorText=ADMIN&amp;page=1"));
            assertTrue(get(client, base.resolve("/audit?text=Batch&actorText=viewer")).body().contains("No matching audit events."));
            assertEquals(400, get(client, base.resolve("/audit?actorText=" + "a".repeat(41))).statusCode());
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
            assertTrue(page.body().contains("/locations/attachments?id=1"));
            assertEquals(403, post(client, base.resolve("/attachments/location"), "id=1&locationId=1").statusCode());
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=1&locationId=1&_csrf=" + csrf(page.body())).statusCode());
            attachmentPage = get(client, base.resolve("/locations/attachments?id=1"));
            assertEquals(200, attachmentPage.statusCode());
            assertTrue(attachmentPage.body().contains("example.txt"));
            assertTrue(attachmentPage.body().contains("location ID 1"));
            assertFalse(attachmentPage.body().contains("maximum.bin"));
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=1&locationId=&_csrf=" + csrf(attachmentPage.body())).statusCode());
            assertFalse(get(client, base.resolve("/locations/attachments?id=1")).body().contains("example.txt"));
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=1&locationId=1&_csrf=" + csrf(attachmentPage.body())).statusCode());
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=2&locationId=1&_csrf=" + csrf(attachmentPage.body())).statusCode());
            attachmentPage = get(client, base.resolve("/locations/attachments?id=1"));
            assertTrue(attachmentPage.body().contains("maximum.bin (archived)"));
            assertEquals(400, get(client, base.resolve("/locations/attachments?id=99999")).statusCode());
            assertEquals(400, get(client, base.resolve("/locations/attachments?id=1&page=-1")).statusCode());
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
            HttpResponse<String> fiscalLookup = get(client, base.resolve("/fiscal-period/lookup?date=2028-01-01"));
            assertEquals(200, fiscalLookup.statusCode(), fiscalLookup.body());
            assertTrue(fiscalLookup.body().contains("FY28: 2028-01-01 to 2028-12-31 OPEN"), fiscalLookup.body());
            assertTrue(get(client, base.resolve("/fiscal-period/lookup?date=2027-12-31")).body()
                    .contains("No fiscal period covers this date."));
            assertEquals(400, get(client, base.resolve("/fiscal-period/lookup?date=invalid")).statusCode());
            assertEquals(302, post(client, base.resolve("/fiscal-period/close"),
                    "id=1&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Fiscal period closed."));
            assertTrue(page.body().contains(" CLOSED"));
            assertTrue(get(client, base.resolve("/fiscal-period/lookup?date=2028-12-31")).body()
                    .contains("FY28: 2028-01-01 to 2028-12-31 CLOSED"));
            HttpResponse<String> jobPage = get(client, base.resolve("/jobs"));
            assertEquals(200, jobPage.statusCode());
            assertTrue(jobPage.body().contains("No completed snapshots."));
            assertTrue(jobPage.body().contains("Configuration readiness history"));
            assertTrue(jobPage.body().contains("Job execution failure history"));
            HttpResponse<String> failuresPage = get(client, base.resolve("/jobs/failures"));
            assertEquals(200, failuresPage.statusCode());
            assertTrue(failuresPage.body().contains("No recorded execution failures."));
            assertEquals(400, get(client, base.resolve("/jobs/failures?page=-1")).statusCode());
            HttpResponse<String> readinessPage = get(client, base.resolve("/jobs/readiness"));
            assertEquals(200, readinessPage.statusCode());
            assertTrue(readinessPage.body().contains("No readiness checks."));
            assertEquals(403, post(client, base.resolve("/jobs/readiness"), "").statusCode());
            assertEquals(302, post(client, base.resolve("/jobs/readiness"),
                    "_csrf=" + csrf(readinessPage.body())).statusCode());
            readinessPage = get(client, base.resolve("/jobs/readiness"));
            assertTrue(readinessPage.body().contains("Readiness check failed"));
            assertTrue(readinessPage.body().contains("FAILED by admin"));
            assertTrue(readinessPage.body().contains("Open periods: 0; active locations: 0"));
            assertEquals(400, get(client, base.resolve("/jobs/readiness?page=-1")).statusCode());
            assertEquals(302, post(client, base.resolve("/locations/status"),
                    "id=1&active=true&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Location status saved."));
            assertEquals(302, post(client, base.resolve("/fiscal-period"),
                    "name=FY29&startsOn=2029-01-01&endsOn=2029-12-31&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Fiscal period created."));
            assertEquals(302, post(client, base.resolve("/jobs/readiness"),
                    "_csrf=" + csrf(readinessPage.body())).statusCode());
            readinessPage = get(client, base.resolve("/jobs/readiness"));
            assertTrue(readinessPage.body().contains("Readiness check passed."));
            assertTrue(readinessPage.body().contains("PASSED by admin"));
            assertTrue(readinessPage.body().contains("Open periods: 1; active locations: 1"));
            String passedReadiness = get(client, base.resolve("/jobs/readiness?status=PASSED")).body();
            assertTrue(passedReadiness.contains("PASSED by admin"));
            assertFalse(passedReadiness.contains("FAILED by admin"));
            String failedReadiness = get(client, base.resolve("/jobs/readiness?status=FAILED")).body();
            assertTrue(failedReadiness.contains("FAILED by admin"));
            assertFalse(failedReadiness.contains("PASSED by admin"));
            assertEquals(400, get(client, base.resolve("/jobs/readiness?status=INVALID")).statusCode());
            assertEquals(400, get(client, base.resolve("/jobs/failures?jobType=INVALID")).statusCode());
            assertEquals(302, post(client, base.resolve("/locations/status"),
                    "id=1&active=false&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Location status saved."));
            assertEquals(302, post(client, base.resolve("/fiscal-period/close"),
                    "id=2&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Fiscal period closed."));
            for (int i = 0; i < 10; i++) {
                assertEquals(302, post(client, base.resolve("/jobs/readiness"),
                        "_csrf=" + csrf(readinessPage.body())).statusCode());
            }
            assertTrue(get(client, base.resolve("/jobs/readiness")).body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/jobs/readiness?status=FAILED")).body()
                    .contains("status=FAILED&amp;page=1"));
            assertTrue(get(client, base.resolve("/jobs/readiness?page=1")).body().contains("Previous</a>"));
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
            page = get(client, base);
            for (int id = 3; id <= 6; id++) {
                assertEquals(302, post(client, base.resolve("/attachments/location"),
                        "id=" + id + "&locationId=1&_csrf=" + csrf(page.body())).statusCode());
            }
            assertEquals(403, post(client, base.resolve("/entity/page-size"), "pageSize=5").statusCode());
            assertEquals(302, post(client, base.resolve("/entity/page-size"),
                    "pageSize=5&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Entity list page size: 5"));
            assertTrue(get(client, base.resolve("/jobs?page=1")).body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/jobs/readiness?page=1")).body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/attachments?page=2")).body().contains("example.txt"));
            assertTrue(get(client, base.resolve("/locations/attachments?id=1&page=1")).body().contains("example.txt"));
            String locationSearchPage = get(client, base.resolve("/locations/attachments?id=1&text=.&status=ALL")).body();
            assertTrue(locationSearchPage.contains("id=1&amp;text=.&amp;status=ALL&amp;page=1"));
            assertTrue(get(client, base.resolve("/locations/attachments?id=1&text=.&status=ALL&page=1"))
                    .body().contains("example.txt"));
            HttpClient pagingViewer = HttpClient.newBuilder().cookieHandler(new CookieManager())
                    .connectTimeout(Duration.ofSeconds(2)).build();
            HttpResponse<String> pagingPage = get(pagingViewer, base);
            assertEquals(302, post(pagingViewer, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(pagingPage.body())).statusCode());
            assertTrue(get(pagingViewer, base.resolve("/notifications?text=Paged&page=2"))
                    .body().contains("Paged notice 0"));
            assertEquals(302, post(pagingViewer, base.resolve("/entity/page-size"),
                    "pageSize=20&_csrf=" + csrf(pagingPage.body())).statusCode());
            assertTrue(get(pagingViewer, base).body().contains("Administrator role required."));
            assertEquals(302, post(client, base.resolve("/entity/page-size"),
                    "pageSize=10&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Entity list page size: 10"));
            assertTrue(get(client, base.resolve("/notifications?text=Paged")).body().contains("No matching notifications."));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=viewer&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertFalse(page.body().contains("Audit trail"));
            assertEquals(403, get(client, base.resolve("/jobs")).statusCode());
            assertEquals(403, get(client, base.resolve("/jobs/readiness")).statusCode());
            assertEquals(403, get(client, base.resolve("/jobs/failures")).statusCode());
            assertEquals(403, get(client, base.resolve("/jobs/readiness?status=FAILED")).statusCode());
            assertEquals(403, get(client, base.resolve("/jobs/failures?jobType=CONFIGURATION_SNAPSHOT&referenceText=123")).statusCode());
            assertEquals(403, get(client, base.resolve("/audit?actorText=admin")).statusCode());
            assertEquals(302, post(client, base.resolve("/jobs/readiness"),
                    "_csrf=" + csrf(page.body())).statusCode());
            assertTrue(get(client, base).body().contains("Administrator role required."));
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
            assertFalse(attachmentPage.body().contains("Save location"));
            assertTrue(get(client, base.resolve("/locations/attachments?id=1")).body().contains("example.txt"));
            assertTrue(get(client, base.resolve("/locations/attachments?id=1")).body().contains("maximum.bin (archived)"));
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=1&locationId=&_csrf=" + csrf(page.body())).statusCode());
            assertTrue(get(client, base).body().contains("Administrator role required."));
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
            assertEquals(400, get(client, base.resolve("/locations/attachments?id=1")).statusCode());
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
            search = get(client, base.resolve("/notifications?readStatus=READ"));
            assertTrue(search.body().contains("Britain notice"));
            assertFalse(search.body().contains("Paged notice 10"));
            search = get(client, base.resolve("/notifications?text=Paged&readStatus=UNREAD"));
            assertTrue(search.body().contains("Paged notice 10"));
            assertTrue(search.body().contains("readStatus=UNREAD"));
            assertTrue(search.body().contains("Next</a>"));
            assertFalse(search.body().contains("Britain notice"));
            assertTrue(get(client, base.resolve("/notifications?text=Paged&readStatus=UNREAD&page=1"))
                    .body().contains("Paged notice 0"));
            assertEquals(400, get(client, base.resolve("/notifications?readStatus=INVALID")).statusCode());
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
            assertEquals(403, post(client, base.resolve("/personas"), "id=bad&name=Bad&role=VIEWER").statusCode());
            assertEquals(302, post(client, base.resolve("/personas"),
                    "id=clerk&name=Clerk&role=VIEWER&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Local persona created."));
            assertTrue(page.body().contains("Clerk (clerk): access revoked"));
            assertEquals(302, post(client, base.resolve("/personas"),
                    "id=manager&name=Manager&role=ADMIN&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Manager (manager, ADMIN)"));
            assertEquals(302, post(client, base.resolve("/personas/entity-access"),
                    "personaId=clerk&allowed=true&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Clerk (clerk): access granted"));
            assertEquals(302, post(client, base.resolve("/notifications"),
                    "recipient=clerk&message=Clerk+notice&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Local notification sent."));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=clerk&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains(">Clerk notice</span>"));
            assertFalse(page.body().contains(">Britain notice</span>"));
            assertFalse(page.body().contains("Create local persona"));
            assertEquals(302, post(client, base.resolve("/personas"),
                    "id=denied&name=Denied&role=ADMIN&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Administrator role required."));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=manager&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Audit trail"));
            HttpClient clerkClient = HttpClient.newBuilder().cookieHandler(new CookieManager())
                    .connectTimeout(Duration.ofSeconds(2)).build();
            HttpResponse<String> clerkPage = get(clerkClient, base);
            assertEquals(302, post(clerkClient, base.resolve("/persona"), "persona=clerk&_csrf=" + csrf(clerkPage.body())).statusCode());
            clerkPage = get(clerkClient, base);
            assertEquals(302, post(clerkClient, base.resolve("/entity/select"), "id=2&_csrf=" + csrf(clerkPage.body())).statusCode());
            assertTrue(get(clerkClient, base).body().contains(">Clerk notice</span>"));
            assertEquals(403, get(clerkClient, base.resolve("/audit")).statusCode());
            assertEquals(403, post(client, base.resolve("/personas/role"), "personaId=clerk&role=ADMIN").statusCode());
            assertEquals(302, post(client, base.resolve("/personas/role"),
                    "personaId=clerk&role=ADMIN&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Persona role saved."));
            assertEquals(200, get(clerkClient, base.resolve("/audit")).statusCode());
            assertEquals(302, post(client, base.resolve("/personas/role"),
                    "personaId=clerk&role=VIEWER&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Clerk (clerk): access granted"));
            assertEquals(403, get(clerkClient, base.resolve("/audit")).statusCode());
            assertEquals(302, post(client, base.resolve("/personas/status"),
                    "personaId=clerk&active=false&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Clerk (clerk, VIEWER) INACTIVE"));
            assertFalse(page.body().contains("<option value=\"clerk\""));
            HttpResponse<String> inactiveNotifications = get(clerkClient, base.resolve("/notifications"));
            assertEquals(200, inactiveNotifications.statusCode());
            assertTrue(inactiveNotifications.body().contains(
                    "The previously selected persona is no longer available; Viewer is selected."),
                    inactiveNotifications.body());
            assertFalse(inactiveNotifications.body().contains(">Clerk notice</span>"), inactiveNotifications.body());
            assertEquals(403, get(clerkClient, base.resolve("/audit")).statusCode());
            clerkPage = get(clerkClient, base);
            assertEquals(302, post(client, base.resolve("/personas/status"),
                    "personaId=clerk&active=true&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Clerk (clerk, VIEWER) ACTIVE"));
            assertEquals(302, post(clerkClient, base.resolve("/persona"), "persona=clerk&_csrf=" + csrf(clerkPage.body())).statusCode());
            assertTrue(get(clerkClient, base).body().contains(">Clerk notice</span>"));
            assertEquals(302, post(client, base.resolve("/personas/entity-access"),
                    "personaId=clerk&allowed=false&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Clerk (clerk): access revoked"));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=clerk&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("previously selected entity is no longer available"));
            assertFalse(page.body().contains(">Clerk notice</span>"));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"), "id=2&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/personas/status"),
                    "personaId=clerk&active=false&_csrf=" + csrf(page.body())).statusCode());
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
            HttpResponse<String> adminEntitySearch = get(client, base.resolve("/entities/search?text=gbp"));
            assertEquals(200, adminEntitySearch.statusCode());
            assertTrue(adminEntitySearch.body().contains("KS-GBP - KitchenSink UK (GBP)"));
            assertEquals(400, get(client, base.resolve("/entities/search?page=-1")).statusCode());
            HttpResponse<String> inaccessibleEntitySearch = get(viewerClient,
                    base.resolve("/entities/search?text=gbp"));
            assertEquals(200, inaccessibleEntitySearch.statusCode());
            assertTrue(inaccessibleEntitySearch.body().contains("No matching accessible entities."),
                    inaccessibleEntitySearch.body());
            assertTrue(inaccessibleEntitySearch.body().contains(
                    "The previously selected entity is no longer available; the default entity is selected."),
                    inaccessibleEntitySearch.body());
            HttpResponse<String> viewerEntitySearch = get(viewerClient, base.resolve("/entities/search?text=eur"));
            assertTrue(viewerEntitySearch.body().contains("KitchenSink Europe Ltd."));
            assertEquals(403, post(viewerClient, base.resolve("/entity/select"), "id=1").statusCode());
            assertTrue(page.body().contains("Clerk (clerk): access revoked"));
            assertTrue(page.body().contains("Manager (manager, ADMIN)"));
            jobPage = get(client, base.resolve("/jobs"));
            assertTrue(jobPage.body().contains("Open periods: 0; active locations: 0; inactive locations: 1; active units: 1; inactive units: 1"));
            HttpResponse<String> inactiveEntityNotifications = get(viewerClient, base.resolve("/notifications"));
            assertEquals(200, inactiveEntityNotifications.statusCode());
            assertFalse(inactiveEntityNotifications.body().contains(">Britain notice</span>"),
                    inactiveEntityNotifications.body());
            assertEquals(403, get(viewerClient, base.resolve("/audit")).statusCode());
            assertEquals(404, get(viewerClient, base.resolve("/attachments/download?id=1")).statusCode());
            assertEquals(200, get(viewerClient, base.resolve("/fiscal-period/lookup?date=2028-01-01")).statusCode());
            assertEquals(400, get(viewerClient, base.resolve("/locations/attachments?id=1")).statusCode());
            assertEquals(302, post(viewerClient, base.resolve("/notifications/read"),
                    "id=1&_csrf=" + csrf(viewerPage.body())).statusCode());
            viewerPage = get(viewerClient, base);
            assertFalse(viewerPage.body().contains(">Britain notice</span>"));
            assertFalse(viewerPage.body().contains("KS-GBP - KitchenSink UK"));
            assertEquals(302, post(viewerClient, base.resolve("/entity/select"),
                    "id=1&_csrf=" + csrf(viewerEntitySearch.body())).statusCode());
            assertEquals(302, post(viewerClient, base.resolve("/entity/select"),
                    "id=2&_csrf=" + csrf(viewerPage.body())).statusCode());
            assertTrue(get(viewerClient, base).body().contains("Entity access denied."));
            assertEquals(302, post(client, base.resolve("/personas/rename"),
                    "personaId=manager&name=Operations+Manager&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Persona name saved."));
            assertTrue(page.body().contains("Operations Manager (manager, ADMIN)"));
            assertEquals(302, post(client, base.resolve("/entity/page-size"),
                    "pageSize=5&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Entity list page size: 5"));
            assertEquals(403, post(client, base.resolve("/platform-sample"), "").statusCode());
            assertEquals(302, post(client, base.resolve("/platform-sample"),
                    "_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            Matcher sampleOption = Pattern.compile("value=\"(\\d+)\"[^>]*>KS-DEMO - KitchenSink Sample Ltd\\.").matcher(page.body());
            assertTrue(sampleOption.find(), page.body());
            sampleEntity = Long.parseLong(sampleOption.group(1));
            assertTrue(page.body().contains("Platform sample ready (entity ID " + sampleEntity + ")"));
            assertTrue(page.body().contains("KS-DEMO - KitchenSink Sample Ltd."));
            assertEquals(302, post(client, base.resolve("/platform-sample"),
                    "_csrf=" + csrf(page.body())).statusCode());
            assertTrue(get(client, base).body().contains("Platform sample ready (entity ID " + sampleEntity + ")"));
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
            assertTrue(page.body().contains("Clerk (clerk): access revoked"));
            assertTrue(page.body().contains("Operations Manager (manager, ADMIN)"));
            assertTrue(page.body().contains("Clerk (clerk, VIEWER) INACTIVE"));
            assertTrue(page.body().contains("Entity list page size: 5"));
            assertEquals(302, post(client, base.resolve("/entity/page-size"),
                    "pageSize=10&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Entity list page size: 10"));
            assertTrue(get(client, base.resolve("/jobs")).body().contains("Open periods: 0; active locations: 0; inactive locations: 1; active units: 1; inactive units: 1"));
            assertTrue(get(client, base.resolve("/jobs/readiness?page=1")).body().contains("FAILED by admin"));
            assertTrue(get(client, base.resolve("/jobs/readiness?status=PASSED")).body().contains("PASSED by admin"));
            assertEquals(302, post(client, base.resolve("/personas/status"),
                    "personaId=clerk&active=true&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/personas/entity-access"),
                    "personaId=clerk&allowed=true&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"), "persona=clerk&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains(">Clerk notice</span>"));
            assertEquals(302, post(client, base.resolve("/persona"), "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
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
            assertTrue(get(client, base.resolve("/locations/attachments?id=1")).body().contains("example.txt"));
            assertEquals(404, get(client, base.resolve("/attachments/download?id=2")).statusCode());
            assertEquals(302, post(client, base.resolve("/persona"), "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("SALES: S- (next 2)"));
            assertTrue(page.body().contains("FY28: 2028-01-01 to 2028-12-31"));
            assertTrue(page.body().contains(" CLOSED"));
            assertTrue(get(client, base.resolve("/fiscal-period/lookup?date=2028-12-31")).body()
                    .contains("FY28: 2028-01-01 to 2028-12-31 CLOSED"));
            assertEquals(302, post(client, base.resolve("/number-series/allocate"),
                    "code=SALES&requestKey=order-1&_csrf=" + csrf(page.body())).statusCode());
            assertTrue(get(client, base).body().contains("Allocated reference: S-1"));
            assertTrue(get(client, base.resolve("/audit?text=Test+Kitchen")).body().contains("Organization renamed to Test Kitchen"));
            assertTrue(get(client, base.resolve("/audit?text=KS-GBP")).body().contains("Legal entity created: KS-GBP"));
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=" + sampleEntity + "&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("KitchenSink Sample Ltd. (EUR)"));
            assertTrue(page.body().contains("DEPOT - Sample depot"));
            assertTrue(page.body().contains("SERVICE - Sample service center"));
            HttpResponse<String> locationSearch = get(client, base.resolve("/locations/search?text=sample&status=INACTIVE"));
            assertEquals(200, locationSearch.statusCode());
            assertTrue(locationSearch.body().contains("SERVICE - Sample service center INACTIVE"));
            assertFalse(locationSearch.body().contains("DEPOT - Sample depot ACTIVE"));
            assertTrue(get(client, base.resolve("/locations/search?text=%25")).body().contains("No matching locations."));
            assertEquals(400, get(client, base.resolve("/locations/search?page=-1")).statusCode());
            assertEquals(400, get(client, base.resolve("/locations/search?status=INVALID")).statusCode());
            assertTrue(page.body().contains("FY29: 2029-01-01 to 2029-12-31"));
            assertTrue(page.body().contains("FY30: 2030-01-01 to 2030-12-31"));
            for (int i = 0; i < 11; i++) {
                assertEquals(302, post(client, base.resolve("/locations"),
                        "code=ZZ-" + i + "&name=Extra+location+" + i + "&_csrf=" + csrf(page.body())).statusCode());
            }
            HttpResponse<String> locationFirstPage = get(client, base);
            assertTrue(locationFirstPage.body().contains("Next locations"));
            assertFalse(locationFirstPage.body().contains("ZZ-9 - Extra location 9"));
            HttpResponse<String> locationSecondPage = get(client, base.resolve("/?locationPage=1"));
            assertTrue(locationSecondPage.body().contains("Previous locations"));
            assertTrue(locationSecondPage.body().contains("ZZ-9 - Extra location 9"));
            assertEquals(400, get(client, base.resolve("/?locationPage=-1")).statusCode());
            locationSearch = get(client, base.resolve("/locations/search?text=extra&status=ACTIVE"));
            assertTrue(locationSearch.body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/locations/search?text=extra&status=ACTIVE&page=1"))
                    .body().contains("ZZ-9 - Extra location 9 ACTIVE"));
            for (int i = 0; i < 11; i++) {
                assertEquals(302, post(client, base.resolve("/units"),
                        "code=ZZU-" + i + "&name=Extra+unit+" + i + "&_csrf=" + csrf(page.body())).statusCode());
            }
            HttpResponse<String> unitFirstPage = get(client, base);
            assertTrue(unitFirstPage.body().contains("Next units"));
            assertFalse(unitFirstPage.body().contains("ZZU-9 - Extra unit 9 (ID "));
            assertFalse(unitFirstPage.body().contains("ZZU-9 - Extra unit 9</option>"));
            HttpResponse<String> unitSecondPage = get(client, base.resolve("/?unitPage=1&locationPage=1"));
            assertTrue(unitSecondPage.body().contains("Previous units"));
            assertTrue(unitSecondPage.body().contains("ZZU-9 - Extra unit 9 (ID "));
            assertTrue(unitSecondPage.body().contains("ZZU-9 - Extra unit 9</option>"));
            assertTrue(unitSecondPage.body().contains("ZZ-9 - Extra location 9"));
            assertEquals(400, get(client, base.resolve("/?unitPage=-1")).statusCode());
            HttpResponse<String> unitSearch = get(client, base.resolve("/units/search?text=extra&status=ACTIVE"));
            assertEquals(200, unitSearch.statusCode());
            assertTrue(unitSearch.body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/units/search?text=extra&status=ACTIVE&page=1"))
                    .body().contains("ZZU-9 - Extra unit 9 (ID "));
            assertTrue(get(client, base.resolve("/units/search?text=%25")).body().contains("No matching organization units."));
            assertEquals(400, get(client, base.resolve("/units/search?page=-1")).statusCode());
            assertEquals(400, get(client, base.resolve("/units/search?status=INVALID")).statusCode());
            HttpResponse<String> targetUnit = get(client, base.resolve("/units/search?text=ZZU-9"));
            Matcher unitId = Pattern.compile("ZZU-9 - Extra unit 9 \\(ID (\\d+)\\)").matcher(targetUnit.body());
            assertTrue(unitId.find());
            HttpResponse<String> targetLocation = get(client, base.resolve("/locations/search?text=ZZ-9"));
            Matcher locationId = Pattern.compile("ZZ-9 - Extra location 9 ACTIVE</span>\\s*<span> \\(ID (\\d+)\\)")
                    .matcher(targetLocation.body());
            assertTrue(locationId.find(), targetLocation.body());
            assertEquals(302, post(client, base.resolve("/locations/unit"),
                    "id=" + locationId.group(1) + "&unitId=" + unitId.group(1) + "&_csrf=" + csrf(targetUnit.body())).statusCode());
            assertTrue(get(client, base.resolve("/locations/search?text=ZZ-9")).body()
                    .contains(" - unit ID " + unitId.group(1)));
            assertTrue(get(client, base.resolve("/?locationPage=1")).body()
                    .contains("Current unit ID " + unitId.group(1) + "</option>"));
            assertEquals(302, post(client, base.resolve("/units"),
                    "code=CHILD&name=Search+child&parentId=" + unitId.group(1) + "&_csrf=" + csrf(targetUnit.body())).statusCode());
            HttpResponse<String> childSearch = get(client, base.resolve("/units/search?text=CHILD"));
            Matcher childId = Pattern.compile("CHILD - Search child \\(ID (\\d+)\\)").matcher(childSearch.body());
            assertTrue(childId.find(), childSearch.body());
            assertTrue(childSearch.body().contains("parent ID " + unitId.group(1)));
            assertEquals(302, post(client, base.resolve("/units/move"),
                    "id=" + childId.group(1) + "&parentId=&_csrf=" + csrf(childSearch.body())).statusCode());
            assertTrue(get(client, base.resolve("/units/search?text=CHILD")).body().contains(" - top level"));
            assertEquals(302, post(client, base.resolve("/units/move"),
                    "id=" + childId.group(1) + "&parentId=" + unitId.group(1) + "&_csrf=" + csrf(childSearch.body())).statusCode());
            assertTrue(get(client, base.resolve("/units/search?text=CHILD")).body().contains("parent ID " + unitId.group(1)));
            HttpResponse<String> sampleAttachments = get(client, base.resolve("/attachments"));
            assertEquals(302, upload(client, base.resolve("/attachments"), csrf(sampleAttachments.body()),
                    "offpage.txt", "Off-page location attachment").statusCode());
            sampleAttachments = get(client, base.resolve("/attachments?text=offpage"));
            Matcher attachmentId = Pattern.compile("offpage\\.txt</a>\\s*<span> \\(ID (\\d+)\\)")
                    .matcher(sampleAttachments.body());
            assertTrue(attachmentId.find(), sampleAttachments.body());
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=" + attachmentId.group(1) + "&locationId=" + locationId.group(1)
                            + "&_csrf=" + csrf(targetLocation.body())).statusCode());
            sampleAttachments = get(client, base.resolve("/attachments?text=offpage"));
            assertTrue(sampleAttachments.body().contains(" - location ID " + locationId.group(1)));
            assertTrue(sampleAttachments.body().contains("selected=\"selected\">Current location ID " + locationId.group(1) + "</option>"));
            assertFalse(sampleAttachments.body().contains("ZZ-9 - Extra location 9</option>"));
            assertEquals(403, post(client, base.resolve("/attachments/location"),
                    "id=" + attachmentId.group(1) + "&locationId=").statusCode());
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=" + attachmentId.group(1) + "&locationId=" + locationId.group(1)
                            + "&_csrf=" + csrf(sampleAttachments.body())).statusCode());
            HttpResponse<String> locationAttachments = get(client, base.resolve("/locations/attachments?id=" + locationId.group(1)));
            assertTrue(locationAttachments.body().contains("offpage.txt"));
            assertTrue(locationAttachments.body().contains("selected=\"selected\">Current location ID " + locationId.group(1) + "</option>"));
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=" + attachmentId.group(1) + "&locationId=&_csrf=" + csrf(locationAttachments.body())).statusCode());
            assertFalse(get(client, base.resolve("/locations/attachments?id=" + locationId.group(1))).body().contains("offpage.txt"));
            assertEquals(302, post(client, base.resolve("/attachments/location"),
                    "id=" + attachmentId.group(1) + "&locationId=" + locationId.group(1)
                            + "&_csrf=" + csrf(targetLocation.body())).statusCode());
            assertEquals(302, post(client, base.resolve("/attachments/archive"),
                    "id=" + attachmentId.group(1) + "&archived=true&_csrf=" + csrf(sampleAttachments.body())).statusCode());
            assertTrue(get(client, base.resolve("/attachments?text=offpage&status=ARCHIVED")).body().contains("offpage.txt (archived)"));
            assertFalse(get(client, base.resolve("/attachments?text=offpage&status=AVAILABLE")).body().contains("offpage.txt"));
            assertTrue(get(client, base.resolve("/locations/attachments?id=" + locationId.group(1) + "&status=ARCHIVED"))
                    .body().contains("offpage.txt (archived)"));
            assertTrue(get(client, base.resolve("/locations/attachments?id=" + locationId.group(1) + "&text=OFFPAGE&status=ARCHIVED"))
                    .body().contains("offpage.txt (archived)"));
            assertTrue(get(client, base.resolve("/locations/attachments?id=" + locationId.group(1) + "&text=missing&status=ARCHIVED"))
                    .body().contains("No matching attachments for this entity."));
            assertEquals(400, get(client, base.resolve("/locations/attachments?id=" + locationId.group(1) + "&text=" + "a".repeat(101))).statusCode());
            assertFalse(get(client, base.resolve("/locations/attachments?id=" + locationId.group(1) + "&status=AVAILABLE"))
                    .body().contains("offpage.txt"));
            assertEquals(400, get(client, base.resolve("/attachments?status=INVALID")).statusCode());
            assertEquals(400, get(client, base.resolve("/locations/attachments?id=" + locationId.group(1) + "&status=INVALID")).statusCode());
            for (int year = 2040; year <= 2050; year++) {
                assertEquals(302, post(client, base.resolve("/fiscal-period"),
                        "name=Extra" + year + "&startsOn=" + year + "-01-01&endsOn=" + year + "-12-31&_csrf=" + csrf(page.body())).statusCode());
            }
            HttpResponse<String> fiscalFirstPage = get(client, base);
            assertTrue(fiscalFirstPage.body().contains("Next periods"));
            assertFalse(fiscalFirstPage.body().contains("Extra2050:"));
            HttpResponse<String> fiscalSecondPage = get(client, base.resolve("/?fiscalPage=1&unitPage=1&locationPage=1"));
            assertTrue(fiscalSecondPage.body().contains("Previous periods"));
            assertTrue(fiscalSecondPage.body().contains("Extra2050: 2050-01-01 to 2050-12-31"));
            assertTrue(fiscalSecondPage.body().contains("ZZU-9 - Extra unit 9 (ID "));
            assertTrue(fiscalSecondPage.body().contains("ZZ-9 - Extra location 9"));
            assertEquals(400, get(client, base.resolve("/?fiscalPage=-1")).statusCode());
            HttpResponse<String> fiscalSearch = get(client, base.resolve("/fiscal-period/search?text=extra&status=OPEN"));
            assertEquals(200, fiscalSearch.statusCode());
            assertTrue(fiscalSearch.body().contains("Next</a>"));
            String nextFiscalSearch = get(client, base.resolve("/fiscal-period/search?text=extra&status=OPEN&page=1")).body();
            assertTrue(nextFiscalSearch.contains("Extra2050: 2050-01-01 to 2050-12-31 OPEN"), nextFiscalSearch);
            assertTrue(get(client, base.resolve("/fiscal-period/search?text=FY&status=CLOSED"))
                    .body().contains("FY29: 2029-01-01 to 2029-12-31 CLOSED"));
            assertEquals(400, get(client, base.resolve("/fiscal-period/search?page=-1")).statusCode());
            assertEquals(400, get(client, base.resolve("/fiscal-period/search?status=INVALID")).statusCode());
            for (int i = 0; i < 11; i++) {
                assertEquals(302, post(client, base.resolve("/number-series"),
                        "code=ZZS-" + i + "&prefix=EXTRA-&_csrf=" + csrf(page.body())).statusCode());
            }
            HttpResponse<String> seriesFirstPage = get(client, base);
            assertTrue(seriesFirstPage.body().contains("Next series"));
            assertFalse(seriesFirstPage.body().contains("ZZS-9: EXTRA- (next 1)"));
            assertFalse(seriesFirstPage.body().contains("ZZS-9</option>"));
            HttpResponse<String> seriesSecondPage = get(client, base.resolve("/?seriesPage=1&fiscalPage=1&unitPage=1&locationPage=1"));
            assertTrue(seriesSecondPage.body().contains("Previous series"));
            assertTrue(seriesSecondPage.body().contains("ZZS-9: EXTRA- (next 1)"));
            assertTrue(seriesSecondPage.body().contains("ZZS-9</option>"));
            assertTrue(seriesSecondPage.body().contains("Extra2050: 2050-01-01 to 2050-12-31"));
            assertTrue(seriesSecondPage.body().contains("ZZU-9 - Extra unit 9 (ID "));
            assertTrue(seriesSecondPage.body().contains("ZZ-9 - Extra location 9"));
            assertEquals(400, get(client, base.resolve("/?seriesPage=-1")).statusCode());
            HttpResponse<String> seriesSearch = get(client, base.resolve("/number-series/search?text=extra"));
            assertEquals(200, seriesSearch.statusCode());
            assertTrue(seriesSearch.body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/number-series/search?text=extra&page=1"))
                    .body().contains("ZZS-9: EXTRA- (next 1)"));
            HttpResponse<String> selectedSeries = get(client, base.resolve("/number-series/search?text=ZZS-9"));
            assertEquals(302, post(client, base.resolve("/number-series/allocate"),
                    "code=ZZS-9&requestKey=search-retry&_csrf=" + csrf(selectedSeries.body())).statusCode());
            assertTrue(get(client, base).body().contains("Allocated reference: EXTRA-1"));
            assertEquals(302, post(client, base.resolve("/number-series/allocate"),
                    "code=ZZS-9&requestKey=search-retry&_csrf=" + csrf(selectedSeries.body())).statusCode());
            assertTrue(get(client, base).body().contains("Allocated reference: EXTRA-1"));
            assertTrue(get(client, base.resolve("/number-series/search?text=%25"))
                    .body().contains("No matching number series."));
            assertEquals(400, get(client, base.resolve("/number-series/search?page=-1")).statusCode());
            for (int i = 0; i < 11; i++) {
                assertEquals(302, post(client, base.resolve("/entity"),
                        "code=ZZENT-" + i + "&name=Extra+Entity+" + i + "&currency=EUR&_csrf=" + csrf(page.body())).statusCode());
            }
            HttpResponse<String> entitySearch = get(client, base.resolve("/entities/search?text=ZZENT"));
            assertTrue(entitySearch.body().contains("Next</a>"));
            assertFalse(entitySearch.body().contains("ZZENT-9 - Extra Entity 9"));
            assertTrue(get(client, base.resolve("/entities/search?text=ZZENT&page=1"))
                    .body().contains("ZZENT-9 - Extra Entity 9 (EUR)"));
            HttpResponse<String> lastEntity = get(client, base.resolve("/entities/search?text=ZZENT-9"));
            assertTrue(lastEntity.body().contains("ZZENT-9 - Extra Entity 9 (EUR)"));
            Matcher entityId = Pattern.compile("name=\"id\" value=\"(\\d+)\"").matcher(lastEntity.body());
            assertTrue(entityId.find());
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=" + entityId.group(1) + "&_csrf=" + csrf(lastEntity.body())).statusCode());
            HttpResponse<String> selectedLastEntity = get(client, base);
            assertTrue(selectedLastEntity.body().contains("Extra Entity 9 (EUR)"));
            assertTrue(selectedLastEntity.body().contains("The chooser shows the first ten accessible entities"));
            assertTrue(selectedLastEntity.body().contains("ZZENT-9 - Extra Entity 9</option>"));
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=" + sampleEntity + "&_csrf=" + csrf(selectedLastEntity.body())).statusCode());
            for (int i = 0; i < 11; i++) {
                assertEquals(302, post(client, base.resolve("/personas"),
                        "id=zzp-" + i + "&name=Extra+Person+" + i + "&role=VIEWER&_csrf=" + csrf(page.body())).statusCode());
            }
            HttpResponse<String> personaFirstPage = get(client, base);
            assertTrue(personaFirstPage.body().contains("Next personas"));
            assertFalse(personaFirstPage.body().contains("Extra Person 9 (zzp-9, VIEWER) ACTIVE"));
            assertFalse(personaFirstPage.body().contains("Extra Person 9 (zzp-9, VIEWER)</option>"));
            assertTrue(personaFirstPage.body().contains("The switcher shows the first ten active personas"));
            HttpResponse<String> personaSecondPage = get(client, base.resolve("/?personaPage=1&seriesPage=1&fiscalPage=1&unitPage=1&locationPage=1"));
            assertTrue(personaSecondPage.body().contains("Previous personas"));
            assertTrue(personaSecondPage.body().contains("Extra Person 9 (zzp-9, VIEWER) ACTIVE"));
            assertTrue(personaSecondPage.body().contains("Extra Person 9 (zzp-9): access revoked"));
            assertTrue(personaSecondPage.body().contains("ZZS-9: EXTRA- (next 2)"));
            assertTrue(personaSecondPage.body().contains("Extra2050: 2050-01-01 to 2050-12-31"));
            assertEquals(302, post(client, base.resolve("/personas/entity-access"),
                    "personaId=zzp-9&allowed=true&_csrf=" + csrf(personaSecondPage.body())).statusCode());
            assertTrue(get(client, base.resolve("/?personaPage=1")).body().contains("Extra Person 9 (zzp-9): access granted"));
            assertEquals(400, get(client, base.resolve("/?personaPage=-1")).statusCode());
            HttpResponse<String> personaSearch = get(client, base.resolve("/personas/search?text=zzp&status=ACTIVE"));
            assertEquals(200, personaSearch.statusCode());
            assertTrue(personaSearch.body().contains("Next</a>"));
            assertTrue(get(client, base.resolve("/personas/search?text=zzp&status=ACTIVE&page=1"))
                    .body().contains("Extra Person 9 (zzp-9, VIEWER) ACTIVE"));
            assertEquals(302, post(client, base.resolve("/personas/status"),
                    "personaId=clerk&active=false&_csrf=" + csrf(page.body())).statusCode());
            assertTrue(get(client, base.resolve("/personas/search?text=clerk&status=INACTIVE"))
                    .body().contains("Clerk (clerk, VIEWER) INACTIVE"));
            assertEquals(400, get(client, base.resolve("/personas/search?page=-1")).statusCode());
            assertEquals(400, get(client, base.resolve("/personas/search?status=INVALID")).statusCode());
            assertTrue(get(client, base.resolve("/personas/select?text=clerk")).body().contains("No matching active personas."));
            assertEquals(400, get(client, base.resolve("/personas/select?page=-1")).statusCode());
            HttpResponse<String> recipients = get(client, base.resolve("/notifications/compose?text=zzp-9"));
            assertEquals(200, recipients.statusCode());
            assertTrue(recipients.body().contains("Extra Person 9 (zzp-9, VIEWER)"));
            assertEquals(302, post(client, base.resolve("/notifications"),
                    "recipient=zzp-9&message=Search+recipient+notice&_csrf=" + csrf(recipients.body())).statusCode());
            HttpResponse<String> selectable = get(client, base.resolve("/personas/select?text=zzp-9"));
            assertEquals(200, selectable.statusCode());
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=zzp-9&_csrf=" + csrf(selectable.body())).statusCode());
            HttpResponse<String> offPagePersona = get(client, base);
            assertTrue(offPagePersona.body().contains("Extra Person 9 (zzp-9, VIEWER)</option>"));
            assertTrue(offPagePersona.body().contains("Search recipient notice"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(offPagePersona.body())).statusCode());
            assertEquals(302, post(client, base.resolve("/persona"), "persona=viewer&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertTrue(page.body().contains("Sample platform configuration is ready to explore."));
            assertEquals(403, get(client, base.resolve("/number-series/search")).statusCode());
            assertEquals(403, get(client, base.resolve("/personas/search")).statusCode());
            assertEquals(403, get(client, base.resolve("/notifications/compose")).statusCode());
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises CRM account creation, history, merge, permissions and restart persistence through the
     * packaged named-module application.
     * @throws Exception if the module-path process or HTTP exchange fails
     */
    @Test
    void crmAccountsMergeAndPersistAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("crm-server.log");
        Process server = start(port, log);
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("CRM account directory"));
            assertEquals(200, get(client, base.resolve("/crm/accounts")).statusCode());
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> directory = get(client, base.resolve("/crm/accounts"));
            assertEquals(200, directory.statusCode());
            HttpResponse<String> sourceCreated = post(client, base.resolve("/crm/accounts/create"),
                    "reference=CRM-SOURCE&name=Example+Kitchens&type=ORGANIZATION&customerIdentifier=CUST-SOURCE&_csrf="
                            + csrf(directory.body()));
            assertEquals(302, sourceCreated.statusCode());
            URI sourceUri = base.resolve(sourceCreated.headers().firstValue("location").orElseThrow());
            Matcher sourceMatcher = Pattern.compile("/crm/accounts/(\\d+)$").matcher(sourceUri.getPath());
            assertTrue(sourceMatcher.find());
            long sourceId = Long.parseLong(sourceMatcher.group(1));

            HttpResponse<String> sourcePage = get(client, sourceUri);
            HttpResponse<String> targetCreated = post(client, base.resolve("/crm/accounts/create"),
                    "reference=CRM-TARGET&name=Example+Kitchens&type=ORGANIZATION&supplierIdentifier=SUP-TARGET&_csrf="
                            + csrf(sourcePage.body()));
            assertEquals(302, targetCreated.statusCode());
            URI targetUri = base.resolve(targetCreated.headers().firstValue("location").orElseThrow());
            Matcher targetMatcher = Pattern.compile("/crm/accounts/(\\d+)$").matcher(targetUri.getPath());
            assertTrue(targetMatcher.find());
            long targetId = Long.parseLong(targetMatcher.group(1));
            HttpResponse<String> targetCreatedPage = get(client, targetUri);
            assertTrue(targetCreatedPage.body().contains("CRM account created."));

            sourcePage = get(client, sourceUri);
            assertTrue(sourcePage.body().contains("Possible duplicates"));
            assertTrue(sourcePage.body().contains("Preview merge into this account"));
            assertEquals(302, post(client, base.resolve("/crm/contacts/create"),
                    "accountId=" + sourceId + "&name=Casey+Example&title=Buyer&email=casey%40example.invalid"
                            + "&phone=000-000-0000&marketingConsent=true&_csrf=" + csrf(sourcePage.body())).statusCode());
            sourcePage = get(client, sourceUri);
            assertTrue(sourcePage.body().contains("Casey Example"));
            assertTrue(sourcePage.body().contains("no communication was sent"));
            assertEquals(302, post(client, base.resolve("/crm/addresses/create"),
                    "accountId=" + sourceId + "&type=SHIPPING&line1=3+Merge+Road&city=Example+City"
                            + "&postalCode=E3+3EE&countryCode=GB&_csrf=" + csrf(sourcePage.body())).statusCode());
            sourcePage = get(client, sourceUri);
            assertTrue(sourcePage.body().contains("3 Merge Road"));
            assertEquals(302, post(client, base.resolve("/crm/addresses/update"),
                    "accountId=" + sourceId + "&addressId=1&type=SHIPPING&line1=4+Merge+Road"
                            + "&city=Example+City&postalCode=E3+3EE&countryCode=GB&_csrf=" + csrf(sourcePage.body())).statusCode());
            sourcePage = get(client, sourceUri);
            assertTrue(sourcePage.body().contains("Address history (1 prior revisions)"));

            HttpResponse<String> preview = get(client,
                    base.resolve("/crm/accounts/merge-preview?sourceId=" + sourceId + "&targetId=" + targetId));
            assertEquals(200, preview.statusCode());
            assertTrue(preview.body().contains("Contacts to move: <strong>1</strong>"));
            assertTrue(preview.body().contains("addresses to move: <strong>1</strong>"));
            assertEquals(302, post(client, base.resolve("/crm/accounts/merge"),
                    "sourceId=" + sourceId + "&targetId=" + targetId + "&confirm=true&_csrf="
                            + csrf(preview.body())).statusCode());

            HttpResponse<String> targetPage = get(client, targetUri);
            assertTrue(targetPage.body().contains("Casey Example"));
            assertTrue(targetPage.body().contains("4 Merge Road"));
            assertTrue(targetPage.body().contains("Address history (1 prior revisions)"));
            assertEquals(302, post(client, base.resolve("/crm/accounts/credit"),
                    "id=" + targetId + "&status=APPROVED&_csrf=" + csrf(targetPage.body())).statusCode());
            assertTrue(get(client, targetUri).body().contains("APPROVED"));
            HttpResponse<String> directoryWithAlias = get(client, base.resolve("/crm/accounts?text=CUST-SOURCE"));
            assertTrue(directoryWithAlias.body().contains("CRM-SOURCE"));
            assertTrue(directoryWithAlias.body().contains("Merged into account " + targetId));

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertTrue(dashboard.body().contains("Viewer (viewer, VIEWER)"));
            assertEquals(302, post(client, base.resolve("/crm/accounts/credit"),
                    "id=" + targetId + "&status=ON_HOLD&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> deniedCrmWrite = get(client, targetUri);
            assertTrue(deniedCrmWrite.body().contains("APPROVED"));
            assertFalse(deniedCrmWrite.body().contains("ON_HOLD"));
            assertTrue(deniedCrmWrite.body().contains("Only administrators may change CRM records."),
                    deniedCrmWrite.body());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            targetPage = get(client, targetUri);
            assertEquals(302, post(client, base.resolve("/crm/accounts/consent"),
                    "id=" + targetId + "&allowed=true&_csrf=" + csrf(targetPage.body())).statusCode());

            HttpResponse<String> territories = get(client, base.resolve("/crm/territories"));
            assertEquals(200, territories.statusCode());
            assertEquals(302, post(client, base.resolve("/crm/territories/create"),
                    "reference=CRM-NORTH&name=Northern+Region&_csrf=" + csrf(territories.body())).statusCode());
            territories = get(client, base.resolve("/crm/territories"));
            Matcher territoryMatcher = Pattern.compile("option value=\"(\\d+)\">CRM-NORTH - Northern Region")
                    .matcher(territories.body());
            assertTrue(territoryMatcher.find(), territories.body());
            long territoryId = Long.parseLong(territoryMatcher.group(1));
            assertEquals(302, post(client, base.resolve("/crm/territories/assign"),
                    "accountId=" + targetId + "&territoryId=" + territoryId
                            + "&_csrf=" + csrf(territories.body())).statusCode());
            assertTrue(get(client, targetUri).body().contains("CRM-NORTH - Northern Region"));

            HttpResponse<String> leads = get(client, base.resolve("/crm/leads"));
            HttpResponse<String> leadCreated = post(client, base.resolve("/crm/leads/create"),
                    "reference=CRM-LEAD&name=Jordan+Example&organizationName=Jordan+Works"
                            + "&accountType=ORGANIZATION&email=jordan%40example.invalid&_csrf="
                            + csrf(leads.body()));
            assertEquals(302, leadCreated.statusCode());
            URI leadUri = base.resolve(leadCreated.headers().firstValue("location").orElseThrow());
            HttpResponse<String> leadPage = get(client, leadUri);
            Matcher leadMatcher = Pattern.compile("/crm/leads/(\\d+)$").matcher(leadUri.getPath());
            assertTrue(leadMatcher.find());
            String leadId = leadMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/crm/leads/qualify"),
                    "id=" + leadId + "&qualified=true&_csrf=" + csrf(leadPage.body())).statusCode());
            HttpResponse<String> conversion = get(client, base.resolve("/crm/leads/" + leadId + "/convert"));
            assertTrue(conversion.body().contains("Confirm conversion"));
            HttpResponse<String> converted = post(client, base.resolve("/crm/leads/convert"),
                    "id=" + leadId + "&confirm=true&_csrf=" + csrf(conversion.body()));
            assertEquals(302, converted.statusCode());
            URI convertedAccountUri = base.resolve(converted.headers().firstValue("location").orElseThrow());
            assertTrue(get(client, convertedAccountUri).body().contains("Jordan Works"));

            HttpResponse<String> pipeline = get(client, base.resolve("/crm/opportunities"));
            assertEquals(302, post(client, base.resolve("/crm/opportunities/create"),
                    "accountId=" + targetId + "&reference=CRM-OPP&name=Kitchen+installation"
                            + "&estimatedValue=1250.00&expectedCloseDate=2027-03-31&_csrf="
                            + csrf(pipeline.body())).statusCode());
            pipeline = get(client, base.resolve("/crm/opportunities?text=CRM-OPP"));
            Matcher opportunityMatcher = Pattern.compile("name=\"id\" value=\"(\\d+)\"")
                    .matcher(pipeline.body());
            assertTrue(opportunityMatcher.find(), pipeline.body());
            String opportunityId = opportunityMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/crm/opportunities/amend"),
                    "id=" + opportunityId + "&estimatedValue=1300.50&expectedCloseDate=2027-04-30&_csrf="
                            + csrf(pipeline.body())).statusCode());
            assertEquals(302, post(client, base.resolve("/crm/opportunities/stage"),
                    "id=" + opportunityId + "&stage=QUALIFICATION&_csrf=" + csrf(pipeline.body())).statusCode());

            HttpResponse<String> activities = get(client, base.resolve("/crm/activities"));
            assertEquals(302, post(client, base.resolve("/crm/activities/create"),
                    "accountId=" + targetId + "&type=FOLLOW_UP&subject=Confirm+delivery"
                            + "&dueDate=2027-02-01&_csrf=" + csrf(activities.body())).statusCode());
            activities = get(client, base.resolve("/crm/activities?text=Confirm"));
            Matcher activityMatcher = Pattern.compile("name=\"id\" value=\"(\\d+)\"")
                    .matcher(activities.body());
            assertTrue(activityMatcher.find(), activities.body());
            String activityId = activityMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/crm/activities/complete"),
                    "id=" + activityId + "&_csrf=" + csrf(activities.body())).statusCode());

            HttpResponse<String> campaigns = get(client, base.resolve("/crm/campaigns"));
            HttpResponse<String> campaignCreated = post(client, base.resolve("/crm/campaigns/create"),
                    "reference=CRM-CAMPAIGN&name=Local+consent+snapshot&targetType=ORGANIZATION&_csrf="
                            + csrf(campaigns.body()));
            assertEquals(302, campaignCreated.statusCode());
            URI campaignUri = base.resolve(campaignCreated.headers().firstValue("location").orElseThrow());
            HttpResponse<String> campaignPage = get(client, campaignUri);
            assertTrue(campaignPage.body().contains("CRM-TARGET"));
            String campaignId = campaignUri.getPath().substring(campaignUri.getPath().lastIndexOf('/') + 1);
            assertEquals(302, post(client, base.resolve("/crm/campaigns/activate"),
                    "id=" + campaignId + "&_csrf=" + csrf(campaignPage.body())).statusCode());
            campaignPage = get(client, campaignUri);
            assertTrue(campaignPage.body().contains("Snapshot count</dt><dd class=\"col-sm-9\">1</dd>"));
            assertEquals(302, post(client, base.resolve("/crm/accounts/consent"),
                    "id=" + targetId + "&allowed=false&_csrf=" + csrf(get(client, targetUri).body())).statusCode());
            campaignPage = get(client, campaignUri);
            assertTrue(campaignPage.body().contains("CRM-TARGET"));
            assertEquals(302, post(client, base.resolve("/crm/campaigns/close"),
                    "id=" + campaignId + "&_csrf=" + csrf(campaignPage.body())).statusCode());

            targetPage = get(client, targetUri);
            assertEquals(302, post(client, base.resolve("/crm/accounts/notes"),
                    "accountId=" + targetId + "&text=Review+the+installation+plan&_csrf="
                            + csrf(targetPage.body())).statusCode());
            assertTrue(get(client, targetUri).body().contains("Review the installation plan"));
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            awaitServer(client, base, server);
            HttpResponse<String> directory = get(client, base.resolve("/crm/accounts?text=CRM-SOURCE"));
            assertTrue(directory.body().contains("Merged into account"));
            HttpResponse<String> target = get(client, base.resolve("/crm/accounts?text=CRM-TARGET"));
            Matcher targetMatcher = Pattern.compile("href=\"/crm/accounts/(\\d+)\"").matcher(target.body());
            assertTrue(targetMatcher.find());
            HttpResponse<String> detail = get(client, base.resolve("/crm/accounts/" + targetMatcher.group(1)));
            assertTrue(detail.body().contains("Casey Example"));
            assertTrue(detail.body().contains("Address history (1 prior revisions)"));
            assertTrue(detail.body().contains("APPROVED"));
            assertTrue(detail.body().contains("Review the installation plan"));
            assertTrue(detail.body().contains("CRM-NORTH - Northern Region"));
            assertTrue(get(client, base.resolve("/crm/leads?text=CRM-LEAD")).body().contains("CONVERTED"));
            assertTrue(get(client, base.resolve("/crm/opportunities?text=CRM-OPP")).body()
                    .contains("QUALIFICATION"));
            assertTrue(get(client, base.resolve("/crm/activities?text=Confirm")).body()
                    .contains("COMPLETED"));
            HttpResponse<String> campaign = get(client, base.resolve("/crm/campaigns?text=CRM-CAMPAIGN"));
            Matcher campaignMatcher = Pattern.compile("href=\"/crm/campaigns/(\\d+)\"")
                    .matcher(campaign.body());
            assertTrue(campaignMatcher.find(), campaign.body());
            HttpResponse<String> campaignDetail = get(client,
                    base.resolve("/crm/campaigns/" + campaignMatcher.group(1)));
            assertTrue(campaignDetail.body().contains("Snapshot count</dt><dd class=\"col-sm-9\">1</dd>"));
            assertTrue(campaignDetail.body().contains("CLOSED"));
        } finally {
            stop(server);
        }
    }

    /** Enforces coverage after every packaged workflow has contributed its execution data. */
    @AfterAll
    static void enforceCoverage() throws IOException {
        verifyCoverage();
    }

    /**
     * Exercises catalog setup, product lifecycle, channel publication and restart persistence in the
     * packaged named-module application.
     * @throws Exception if the module-path process or HTTP exchange fails
     */
    @Test
    void catalogPublicationPersistsAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("catalog-server.log");
        Process server = start(port, log);
        String skuId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("Product catalog"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(200, catalogPage.statusCode());
            assertTrue(catalogPage.body().contains("Create a product and first draft SKU"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=ACCEPTANCE&name=Acceptance+Products&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=ACCEPTANCE&name=Acceptance+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=ACCEPT-1&name=Acceptance+Pump&familyCode=ACCEPTANCE&categoryCode=ACCEPTANCE"
                            + "&unitCode=EA&trackingPolicy=BULK&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog?text=ACCEPT-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            skuId = skuMatcher.group(1);

            URI skuUri = base.resolve("/catalog/sku/" + skuId);
            HttpResponse<String> skuPage = get(client, skuUri);
            assertTrue(skuPage.body().contains("ACCEPTANCE"));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> publications = get(client, base.resolve("/catalog/publications"));
            HttpResponse<String> created = post(client, base.resolve("/catalog/publications"),
                    "code=ACCEPT-CATALOG&name=Acceptance+Channel+Catalog&channel=B2B&_csrf="
                            + csrf(publications.body()));
            assertEquals(302, created.statusCode());
            URI publicationUri = base.resolve(created.headers().firstValue("location").orElseThrow());
            HttpResponse<String> publication = get(client, publicationUri);
            assertTrue(publication.body().contains("Acceptance Channel Catalog"));
            String publicationId = publicationUri.getPath()
                    .substring(publicationUri.getPath().lastIndexOf('/') + 1);
            assertEquals(302, post(client, base.resolve("/catalog/publications/include"),
                    "publicationId=" + publicationId + "&skuId=" + skuId + "&_csrf="
                            + csrf(publication.body())).statusCode());
            publication = get(client, publicationUri);
            assertTrue(publication.body().contains("ACCEPT-1"));
            assertEquals(302, post(client, base.resolve("/catalog/publications/status"),
                    "publicationId=" + publicationId + "&status=ACTIVE&_csrf="
                            + csrf(publication.body())).statusCode());
            HttpResponse<String> channel = get(client, base.resolve("/catalog/channel?channel=B2B"));
            assertTrue(channel.body().contains("ACCEPT-1"));
            assertTrue(channel.body().contains("Acceptance Pump"));

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=VIEWER-DENIED&name=Denied&_csrf=" + csrf(dashboard.body())).statusCode());
            assertTrue(get(client, base.resolve("/catalog")).body()
                    .contains("Only administrators may change catalog records."));
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            awaitServer(client, base, server);
            HttpResponse<String> channel = get(client, base.resolve("/catalog/channel?channel=B2B"));
            assertTrue(channel.body().contains("ACCEPT-1"));
            assertTrue(channel.body().contains("Acceptance Pump"));
            assertTrue(get(client, base.resolve("/catalog/sku/" + skuId)).body().contains("ACTIVE"));
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises catalog-to-pricing integration, a precise non-posting quote and restart persistence.
     * @throws Exception if the module-path process or HTTP exchange fails
     */
    @Test
    void pricingQuotePersistsAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("pricing-server.log");
        Process server = start(port, log);
        String priceBookId;
        String skuId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("Pricing workbench"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=PRICE-ACCEPT&name=Pricing+Acceptance&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=PRICE-ACCEPT&name=Pricing+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=PRICE-ACCEPT-1&name=Priced+Pump&familyCode=PRICE-ACCEPT"
                            + "&categoryCode=PRICE-ACCEPT&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog?text=PRICE-ACCEPT-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            skuId = skuMatcher.group(1);
            HttpResponse<String> skuPage = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(200, pricingPage.statusCode());
            assertTrue(pricingPage.body().contains("STANDARD"));
            assertEquals(302, post(client, base.resolve("/pricing/books"),
                    "code=PRICE-ACCEPT&name=Acceptance+Price+Book&channel=B2C&currency=EUR"
                            + "&markupPercent=0&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            Matcher bookMatcher = Pattern.compile("Draft price book created \\(ID (\\d+)\\)\\.")
                    .matcher(pricingPage.body());
            assertTrue(bookMatcher.find(), pricingPage.body());
            priceBookId = bookMatcher.group(1);

            assertEquals(302, post(client, base.resolve("/pricing/books/item"),
                    "priceBookId=" + priceBookId + "&skuId=" + skuId + "&unitPrice=25"
                            + "&taxCategoryCode=STANDARD&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books/status"),
                    "id=" + priceBookId + "&status=ACTIVE&_csrf=" + csrf(pricingPage.body())).statusCode());
            HttpResponse<String> quote = get(client, base.resolve("/pricing/simulate?priceBookId="
                    + priceBookId + "&lines=" + skuId + "%3A1&targetCurrency=EUR&countryCode=DE&asOf=2025-06-15"));
            assertEquals(200, quote.statusCode());
            assertTrue(quote.body().contains("35.58"), quote.body());
            assertTrue(quote.body().contains("Book unit price selected"));
            assertTrue(get(client, base.resolve("/pricing/history?kind=book&id=" + priceBookId))
                    .body().contains("ACTIVE"));

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books/status"),
                    "id=" + priceBookId + "&status=CLOSED&_csrf=" + csrf(pricingPage.body())).statusCode());
            assertTrue(get(client, base.resolve("/pricing"))
                    .body().contains("Only administrators may change pricing records."));
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            awaitServer(client, base, server);
            HttpResponse<String> pricingPage = get(client, base.resolve("/pricing?text=PRICE-ACCEPT"));
            assertEquals(200, pricingPage.statusCode());
            assertTrue(pricingPage.body().contains("Acceptance Price Book"));
            assertTrue(get(client, base.resolve("/pricing/book?id=" + priceBookId))
                    .body().contains("PRICE-ACCEPT-1"));
            HttpResponse<String> quote = get(client, base.resolve("/pricing/simulate?priceBookId="
                    + priceBookId + "&lines=" + skuId + "%3A1&targetCurrency=EUR&countryCode=DE&asOf=2025-06-15"));
            assertEquals(200, quote.statusCode());
            assertTrue(quote.body().contains("35.58"));
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises a Catalog-linked asset impairment acceptance and disposal review through packaged CSRF protection.
     * @throws Exception if the module-path process or HTTP exchange fails
     */
    @Test
    void assetImpairmentApprovalAndDisposalRequireCsrfAndExplicitConfirmation() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("assets-server.log");
        Process server = start(port, log);
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=ASSET-ACCEPT&name=Asset+Acceptance&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=ASSET-ACCEPT&name=Asset+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=ASSET-ACCEPT-1&name=Acceptance+Equipment&familyCode=ASSET-ACCEPT"
                            + "&categoryCode=ASSET-ACCEPT&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog?text=ASSET-ACCEPT-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            String skuId = skuMatcher.group(1);
            HttpResponse<String> skuPage = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            LocalDate inServiceOn = LocalDate.now(ZoneOffset.UTC).minusMonths(1).withDayOfMonth(1);
            LocalDate periodEndsOn = inServiceOn.withDayOfMonth(inServiceOn.lengthOfMonth());
            HttpResponse<String> assetPage = get(client, base.resolve("/assets"));
            assertTrue(assetPage.body().contains("Current register by cost center"));
            HttpResponse<String> acquisition = post(client, base.resolve("/assets"),
                    "reference=ASSET-REGISTER-1&catalogSkuId=" + skuId
                            + "&serialReference=&acquisitionReference=ASSET-AP-1&acquiredOn=" + inServiceOn
                            + "&costAmount=1200&residualValue=120&usefulLifeMonths=12&method=STRAIGHT_LINE"
                            + "&decliningAnnualRate=&costCenterId=&idempotencyKey=asset-accept-acquisition&_csrf="
                            + csrf(assetPage.body()));
            assertEquals(302, acquisition.statusCode());
            assetPage = get(client, base.resolve("/assets?q=ASSET-REGISTER-1"));
            Matcher assetMatcher = Pattern.compile("action=\"/assets/(\\d+)/activate\"")
                    .matcher(assetPage.body());
            assertTrue(assetMatcher.find(), assetPage.body());
            String assetId = assetMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/assets/" + assetId + "/activate"),
                    "inServiceOn=" + inServiceOn + "&activationNote=Fictional+acceptance+activation&_csrf="
                            + csrf(assetPage.body())).statusCode());

            assetPage = get(client, base.resolve("/assets?q=ASSET-REGISTER-1"));
            assertTrue(assetPage.body().contains("No impairment history."), assetPage.body());
            assertEquals(302, post(client, base.resolve("/assets/" + assetId + "/impairments"),
                    "effectiveOn=" + inServiceOn.withDayOfMonth(1)
                            + "&amount=100.00&reference=ASSET-IMPAIRMENT-1"
                            + "&reason=Fictional+impairment+for+depreciation"
                            + "&idempotencyKey=asset-accept-impairment&_csrf="
                            + csrf(assetPage.body())).statusCode());
            assetPage = get(client, base.resolve("/assets?q=ASSET-REGISTER-1"));
            assertTrue(assetPage.body().contains("Impairment history"), assetPage.body());
            assertTrue(assetPage.body().contains("EUR 100.00"), assetPage.body());
            assertTrue(assetPage.body().contains("Fictional impairment for depreciation"), assetPage.body());
            assertTrue(assetPage.body().contains("PREVIEW"), assetPage.body());
            Matcher impairmentMatcher = Pattern.compile("action=\"/assets/impairments/(\\d+)/approve\"")
                    .matcher(assetPage.body());
            assertTrue(impairmentMatcher.find(), assetPage.body());
            String impairmentId = impairmentMatcher.group(1);
            assertEquals(403, post(client, base.resolve("/assets/impairments/" + impairmentId + "/approve"), "")
                    .statusCode());
            assetPage = get(client, base.resolve("/assets?q=ASSET-REGISTER-1"));
            assertTrue(assetPage.body().contains("PREVIEW"), assetPage.body());
            assertEquals(302, post(client, base.resolve("/assets/impairments/" + impairmentId + "/approve"),
                    "_csrf=" + csrf(assetPage.body())).statusCode());
            assetPage = get(client, base.resolve("/assets?q=ASSET-REGISTER-1"));
            assertTrue(assetPage.body().contains("APPROVED_PREVIEW"), assetPage.body());
            assertTrue(assetPage.body().contains("NOT_POSTED"), assetPage.body());
            assertFalse(Pattern.compile("action=\"/assets/impairments/" + impairmentId + "/approve\"")
                    .matcher(assetPage.body()).find(), assetPage.body());

            assertEquals(302, post(client, base.resolve("/assets/" + assetId + "/depreciation"),
                    "periodStartsOn=" + inServiceOn.withDayOfMonth(1) + "&periodEndsOn=" + periodEndsOn
                            + "&idempotencyKey=asset-accept-depreciation&_csrf=" + csrf(assetPage.body())).statusCode());
            assetPage = get(client, base.resolve("/assets?q=ASSET-REGISTER-1"));
            Matcher previewMatcher = Pattern.compile("action=\"/assets/depreciation/(\\d+)/approve\"")
                    .matcher(assetPage.body());
            assertTrue(previewMatcher.find(), assetPage.body());
            assertEquals(302, post(client, base.resolve("/assets/depreciation/" + previewMatcher.group(1) + "/approve"),
                    "_csrf=" + csrf(assetPage.body())).statusCode());

            assetPage = get(client, base.resolve("/assets?q=ASSET-REGISTER-1"));
            HttpResponse<String> review = post(client, base.resolve("/assets/" + assetId + "/disposals"),
                    "disposedOn=" + periodEndsOn + "&proceeds=125&reference=ASSET-DISPOSAL-1"
                            + "&reason=Fictional+acceptance+disposal&idempotencyKey=asset-accept-disposal&_csrf="
                            + csrf(assetPage.body()));
            assertEquals(200, review.statusCode(), review.body());
            assertTrue(review.body().contains("Disposal review"), review.body());
            assertTrue(review.body().contains("Estimated gain/loss"), review.body());
            assertTrue(review.body().contains("EUR 1018.33"), review.body());
            assertTrue(review.body().contains("EUR -893.33"), review.body());
            assertTrue(review.body().contains("does not create an Accounting journal"), review.body());
            Matcher tokenMatcher = Pattern.compile("name=\"confirmationToken\"\\s+value=\"([^\"]+)\"")
                    .matcher(review.body());
            assertTrue(tokenMatcher.find(), review.body());
            String confirmationToken = tokenMatcher.group(1);

            assertEquals(403, post(client, base.resolve("/assets/confirm"),
                    "confirmationToken=" + confirmationToken).statusCode());
            HttpResponse<String> confirmed = post(client, base.resolve("/assets/confirm"),
                    "confirmationToken=" + confirmationToken + "&_csrf=" + csrf(review.body()));
            assertEquals(302, confirmed.statusCode());
            assertEquals("/assets", confirmed.headers().firstValue("location").orElseThrow());
            HttpResponse<String> persisted = get(client, base.resolve("/assets?q=ASSET-REGISTER-1"));
            assertTrue(persisted.body().contains("DISPOSED"), persisted.body());
            assertTrue(persisted.body().contains("NOT_POSTED"), persisted.body());
            assertTrue(persisted.body().contains("Current register by cost center"), persisted.body());
        } finally {
            stop(server);
        }
    }

    /** Workflow job landing and family routes render in the packaged shared shell and remain administrator-only. */
    @Test
    void workflowJobScreensRenderInSharedShellAndRejectViewer() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Process server = start(port, temporary.resolve("workflow-job-ui.log"));
        try {
            HttpResponse<String> home = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(home.body())).statusCode());

            HttpResponse<String> landing = get(client, base.resolve("/workflow/jobs"));
            assertEquals(200, landing.statusCode());
            assertTrue(landing.body().contains("ks-app-shell"), landing.body());
            assertTrue(landing.body().contains("Workflow jobs"), landing.body());
            assertTrue(landing.body().contains("/workflow/jobs/subscription-billing"), landing.body());
            assertTrue(landing.body().contains("/workflow/jobs/fixed-asset-depreciation"), landing.body());

            HttpResponse<String> subscriptions = get(client, base.resolve("/workflow/jobs/subscription-billing"));
            assertEquals(200, subscriptions.statusCode());
            assertTrue(subscriptions.body().contains("ks-app-shell"), subscriptions.body());
            assertTrue(subscriptions.body().contains("Select renewal previews"), subscriptions.body());

            HttpResponse<String> assets = get(client, base.resolve("/workflow/jobs/fixed-asset-depreciation"));
            assertEquals(200, assets.statusCode());
            assertTrue(assets.body().contains("ks-app-shell"), assets.body());
            assertTrue(assets.body().contains("Select in-service assets"), assets.body());

            home = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(home.body())).statusCode());
            HttpResponse<String> viewerJobs = get(client, base.resolve("/workflow/jobs"));
            assertEquals(403, viewerJobs.statusCode(), viewerJobs.body());
            assertFalse(viewerJobs.body().contains("Unexpected error"), viewerJobs.body());
        } finally {
            stop(server);
        }
    }

    /**
     * Covers the fixed-asset half of E2E-07 through packaged HTTP, public Workflow producers and a file restart.
     * Payroll remains outside this issue's scope.
     * @throws Exception if a module-path process or HTTP exchange fails
     */
    @Test
    void fixedAssetHalfOfE2E07ReconcilesAndPersistsAcrossPackagedRestart() throws Exception {
        int setupPort = reservePort();
        URI setupBase = URI.create("http://127.0.0.1:" + setupPort);
        HttpClient setupClient = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Process setupServer = start(setupPort, temporary.resolve("e2e07-asset-setup.log"));
        long assetId;
        try {
            HttpResponse<String> home = awaitServer(setupClient, setupBase, setupServer);
            assertEquals(302, post(setupClient, setupBase.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(home.body())).statusCode());

            HttpResponse<String> catalogPage = get(setupClient, setupBase.resolve("/catalog"));
            assertEquals(302, post(setupClient, setupBase.resolve("/catalog/families"),
                    "code=E2E07&name=Fixed+Asset+Acceptance&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(setupClient, setupBase.resolve("/catalog"));
            assertEquals(302, post(setupClient, setupBase.resolve("/catalog/categories"),
                    "code=E2E07&name=Fictional+Asset+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(setupClient, setupBase.resolve("/catalog"));
            assertEquals(302, post(setupClient, setupBase.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(setupClient, setupBase.resolve("/catalog"));
            assertEquals(302, post(setupClient, setupBase.resolve("/catalog/products"),
                    "sku=E2E07-PRESS-1&name=Fictional+Workshop+Press&familyCode=E2E07"
                            + "&categoryCode=E2E07&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(setupClient, setupBase.resolve("/catalog?text=E2E07-PRESS-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            String skuId = skuMatcher.group(1);
            HttpResponse<String> skuPage = get(setupClient, setupBase.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(setupClient, setupBase.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> assetPage = get(setupClient, setupBase.resolve("/assets"));
            String acquisition = "reference=E2E07-ASSET-1&catalogSkuId=" + skuId
                    + "&serialReference=&acquisitionReference=E2E07-AP-1&acquiredOn=2026-01-01"
                    + "&costAmount=1200&residualValue=0&usefulLifeMonths=5&method=STRAIGHT_LINE"
                    + "&decliningAnnualRate=&costCenterId=&idempotencyKey=E2E07-ACQ-1&_csrf="
                    + csrf(assetPage.body());
            assertEquals(302, post(setupClient, setupBase.resolve("/assets"), acquisition).statusCode());
            assetPage = get(setupClient, setupBase.resolve("/assets?q=E2E07-ASSET-1"));
            Matcher assetMatcher = Pattern.compile("action=\"/assets/(\\d+)/activate\"")
                    .matcher(assetPage.body());
            assertTrue(assetMatcher.find(), assetPage.body());
            assetId = Long.parseLong(assetMatcher.group(1));
            assertEquals(302, post(setupClient, setupBase.resolve("/assets/" + assetId + "/activate"),
                    "inServiceOn=2026-01-01&activationNote=Fictional+E2E-07+asset&_csrf="
                            + csrf(assetPage.body())).statusCode());
            assetPage = get(setupClient, setupBase.resolve("/assets?q=E2E07-ASSET-1"));
            assertTrue(assetPage.body().contains("E2E07-ASSET-1"), assetPage.body());
            assertTrue(assetPage.body().contains("IN_SERVICE"), assetPage.body());
            assertTrue(assetPage.body().contains("NOT_POSTED"), assetPage.body());
        } finally {
            stop(setupServer);
        }

        Path database = temporary.resolve("data/kitchensink").toAbsolutePath().normalize();
        Files.createDirectories(database.getParent());
        String databaseUrl = "jdbc:h2:file:" + database;
        FixedAssetLifecycleFixture.Evidence evidence;
        try (ConfigurableApplicationContext application = startAssetLifecycleContext(databaseUrl)) {
            evidence = FixedAssetLifecycleFixture.execute(application, assetId);
        }

        int restartPort = reservePort();
        URI restartBase = URI.create("http://127.0.0.1:" + restartPort);
        HttpClient restartClient = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Process restartedServer = start(restartPort, temporary.resolve("e2e07-asset-restart.log"));
        try {
            HttpResponse<String> home = awaitServer(restartClient, restartBase, restartedServer);
            assertEquals(302, post(restartClient, restartBase.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(home.body())).statusCode());
            HttpResponse<String> assetPage = get(restartClient, restartBase.resolve("/assets?q=E2E07-ASSET-1"));
            assertEquals(200, assetPage.statusCode());
            assertTrue(assetPage.body().contains("E2E07-ASSET-1"), assetPage.body());
            assertTrue(assetPage.body().contains("DISPOSED"), assetPage.body());
            assertTrue(assetPage.body().contains("DISPOSAL_POSTED"), assetPage.body());
            assertTrue(assetPage.body().contains("E2E07-CENTER"), assetPage.body());

            assertJournalPage(restartClient, restartBase, evidence.capitalization().reclassJournalId(),
                    "FA-CAPITALIZATION", evidence.capitalization().sourceReference(), "1200.00");
            assertJournalPage(restartClient, restartBase, evidence.capitalization().apJournalId(),
                    "SUPPLIER-EXPENSE", "E2E07-AP-1", "1200.00", "240.00", "1440.00");
            assertJournalPage(restartClient, restartBase, evidence.januaryCharge().journalId(),
                    "FA-DEPRECIATION", evidence.januaryCharge().sourceReference(), "240.00");
            assertJournalPage(restartClient, restartBase, evidence.impairmentCharge().journalId(),
                    "FA-IMPAIRMENT", evidence.impairmentCharge().sourceReference(), "100.00");
            assertJournalPage(restartClient, restartBase, evidence.disposalPosting().reclassJournalId(),
                    "FA-DISPOSAL", evidence.disposalPosting().sourceReference(),
                    "910.00", "100.00", "140.00", "50.00", "1200.00");
            assertJournalPage(restartClient, restartBase, evidence.receivable().journalId(),
                    "ASSET-DISPOSAL-AR", evidence.receivable().reference(), "168.00", "140.00", "28.00");

            home = get(restartClient, restartBase);
            assertEquals(302, post(restartClient, restartBase.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(home.body())).statusCode());
            HttpResponse<String> viewerAssets = get(restartClient, restartBase.resolve("/assets"));
            assertFalse(viewerAssets.body().contains("E2E07-ASSET-1"), viewerAssets.body());
            assertFalse(viewerAssets.body().contains("1200.00"), viewerAssets.body());
        } finally {
            stop(restartedServer);
        }

        try (ConfigurableApplicationContext reloaded = startAssetLifecycleContext(databaseUrl)) {
            FixedAssetLifecycleFixture.replay(reloaded, evidence);
        }
    }

    private void assertJournalPage(HttpClient client, URI base, long journalId, String sourceType,
                                   String sourceReference, String... amounts) throws Exception {
        HttpResponse<String> page = get(client, base.resolve("/accounting/journal/" + journalId));
        assertEquals(200, page.statusCode(), page.body());
        assertTrue(page.body().contains(sourceType), page.body());
        assertTrue(page.body().contains(sourceReference), page.body());
        for (String amount : amounts) {
            assertTrue(page.body().contains(amount), page.body());
        }
    }

    private ConfigurableApplicationContext startAssetLifecycleContext(String databaseUrl) {
        Class<?> applicationClass;
        try {
            applicationClass = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("KitchenSink application composition root is unavailable.", exception);
        }
        return new SpringApplicationBuilder(applicationClass).web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + databaseUrl, "--spring.datasource.username=sa",
                        "--spring.datasource.password=", "--spring.main.banner-mode=off");
    }

    /**
     * Exercises a Catalog-to-Inventory receipt through the packaged module path and restart.
     * @throws Exception if the module-path process or HTTP exchange fails
     */
    @Test
    void inventoryReceiptPersistsAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("inventory-server.log");
        Process server = start(port, log);
        String receiptId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("Inventory and stock"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=INV-ACCEPT&name=Inventory+Acceptance&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=INV-ACCEPT&name=Inventory+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=INV-ACCEPT-1&name=Inventory+Part&familyCode=INV-ACCEPT"
                            + "&categoryCode=INV-ACCEPT&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog?text=INV-ACCEPT-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            String skuId = skuMatcher.group(1);
            HttpResponse<String> skuPage = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> inventoryPage = get(client, base.resolve("/inventory"));
            assertEquals(200, inventoryPage.statusCode());
            assertEquals(302, post(client, base.resolve("/inventory/warehouses"),
                    "code=INV-WH&name=Inventory+Warehouse&_csrf=" + csrf(inventoryPage.body())).statusCode());
            inventoryPage = get(client, base.resolve("/inventory"));
            String warehouseId = optionId(inventoryPage.body(), "newBinWarehouse");
            assertEquals(302, post(client, base.resolve("/inventory/bins"),
                    "warehouseId=" + warehouseId + "&code=MAIN&name=Main+Bin&_csrf="
                            + csrf(inventoryPage.body())).statusCode());
            inventoryPage = get(client, base.resolve("/inventory"));
            String binId = optionId(inventoryPage.body(), "receiptBin");
            HttpResponse<String> created = post(client, base.resolve("/inventory/receipts"),
                    "reference=INV-RCV&binId=" + binId + "&date=2030-06-15&description=Opening+stock"
                            + "&skuId=" + skuId + "&quantity=2&unitCode=EA&unitCost=4&_csrf="
                            + csrf(inventoryPage.body()));
            assertEquals(302, created.statusCode());
            URI receiptUri = base.resolve(created.headers().firstValue("location").orElseThrow());
            receiptId = receiptUri.getPath().substring(receiptUri.getPath().lastIndexOf('/') + 1);
            HttpResponse<String> receiptPage = get(client, receiptUri);
            assertTrue(receiptPage.body().contains("DRAFT"));
            assertEquals(302, post(client, base.resolve("/inventory/receipts/" + receiptId + "/post"),
                    "_csrf=" + csrf(receiptPage.body())).statusCode());
            inventoryPage = get(client, base.resolve("/inventory?documentText=INV-RCV"));
            assertTrue(inventoryPage.body().contains("INV-ACCEPT-1"));
            assertTrue(inventoryPage.body().contains("2.000000"));
            assertTrue(inventoryPage.body().contains("INV-RCV"));

            String inventoryCsrf = csrf(inventoryPage.body());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            assertEquals(302, post(client, base.resolve("/inventory/warehouses"),
                    "code=VIEW-DENY&name=Denied&_csrf=" + inventoryCsrf).statusCode());
            assertTrue(get(client, base.resolve("/inventory")).body()
                    .contains("Only the local administrator may change inventory."));
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            awaitServer(client, base, server);
            HttpResponse<String> inventoryPage = get(client, base.resolve("/inventory?documentText=INV-RCV"));
            assertTrue(inventoryPage.body().contains("INV-ACCEPT-1"));
            assertTrue(inventoryPage.body().contains("2.000000"));
            assertTrue(inventoryPage.body().contains("INV-RCV"));
            assertTrue(get(client, base.resolve("/inventory/receipts/" + receiptId)).body().contains("POSTED"));
        } finally {
            stop(server);
        }
    }

    /**
     * Audits Inventory reservation idempotency, release rollback and restart persistence.
     * @throws Exception if the child process or HTTP exchange fails
     */
    @Test
    void inventoryReservationRetriesAndReleaseRollbackPersistAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        HttpClient concurrentClient = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("inventory-reservation-server.log");
        Process server = start(port, log);
        String reservationPath;
        String concurrentReservationPath;
        String otherEntityReservationPath;
        String otherEntityId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> concurrentDashboard = awaitServer(concurrentClient, base, server);
            assertEquals(302, post(concurrentClient, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(concurrentDashboard.body())).statusCode());

            HttpResponse<String> catalog = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=QA-RSV&name=Reservation+QA&_csrf=" + csrf(catalog.body())).statusCode());
            catalog = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=QA-RSV&name=Reservation+Category&_csrf=" + csrf(catalog.body())).statusCode());
            catalog = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalog.body())).statusCode());
            catalog = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=QA-RSV-1&name=Reservation+Part&familyCode=QA-RSV"
                            + "&categoryCode=QA-RSV&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalog.body())).statusCode());
            catalog = get(client, base.resolve("/catalog?text=QA-RSV-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalog.body());
            assertTrue(skuMatcher.find(), catalog.body());
            String skuId = skuMatcher.group(1);
            HttpResponse<String> sku = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(sku.body())).statusCode());

            HttpResponse<String> inventory = get(client, base.resolve("/inventory"));
            assertEquals(302, post(client, base.resolve("/inventory/warehouses"),
                    "code=QA-RSV-WH&name=Reservation+Warehouse&_csrf="
                            + csrf(inventory.body())).statusCode());
            inventory = get(client, base.resolve("/inventory"));
            String warehouseId = optionId(inventory.body(), "newBinWarehouse");
            assertEquals(302, post(client, base.resolve("/inventory/bins"),
                    "warehouseId=" + warehouseId + "&code=QA-RSV-BIN&name=Reservation+Bin&_csrf="
                            + csrf(inventory.body())).statusCode());
            inventory = get(client, base.resolve("/inventory"));
            String binId = optionId(inventory.body(), "receiptBin");
            HttpResponse<String> receipt = post(client, base.resolve("/inventory/receipts"),
                    "reference=QA-RSV-RCV&binId=" + binId + "&date=2030-06-15"
                            + "&description=Reservation+opening&skuId=" + skuId
                            + "&quantity=4&unitCode=EA&unitCost=4&_csrf="
                            + csrf(inventory.body()));
            assertEquals(302, receipt.statusCode());
            URI receiptUri = base.resolve(receipt.headers().firstValue("location").orElseThrow());
            String receiptId = receiptUri.getPath().substring(receiptUri.getPath().lastIndexOf('/') + 1);
            HttpResponse<String> receiptPage = get(client, receiptUri);
            assertEquals(302, post(client, base.resolve("/inventory/receipts/" + receiptId + "/post"),
                    "_csrf=" + csrf(receiptPage.body())).statusCode());

            inventory = get(client, base.resolve("/inventory"));
            HttpResponse<String> rejectedReservation = post(client, base.resolve("/inventory/reservations"),
                    "reference=QA-RSV-FAIL&skuId=" + skuId + "&quantity=5&unitCode=EA"
                            + "&date=2030-06-15&_csrf=" + csrf(inventory.body()));
            assertEquals(302, rejectedReservation.statusCode());
            assertEquals("/inventory", rejectedReservation.headers().firstValue("location").orElseThrow());
            inventory = get(client, base.resolve("/inventory"));
            HttpResponse<String> recoveredReservation = post(client, base.resolve("/inventory/reservations"),
                    "reference=QA-RSV-FAIL&skuId=" + skuId + "&quantity=1&unitCode=EA"
                            + "&date=2030-06-15&_csrf=" + csrf(inventory.body()));
            assertEquals(302, recoveredReservation.statusCode());
            String recoveredReservationPath = recoveredReservation.headers().firstValue("location").orElseThrow();
            assertTrue(get(client, base.resolve(recoveredReservationPath)).body().contains("ACTIVE"));

            inventory = get(client, base.resolve("/inventory"));
            HttpResponse<String> reservation = post(client, base.resolve("/inventory/reservations"),
                    "reference=QA-RSV-REF&skuId=" + skuId + "&quantity=1&unitCode=EA"
                            + "&date=2030-06-15&_csrf=" + csrf(inventory.body()));
            assertEquals(302, reservation.statusCode());
            reservationPath = reservation.headers().firstValue("location").orElseThrow();

            HttpResponse<String> exactRetry = post(client, base.resolve("/inventory/reservations"),
                    "reference=QA-RSV-REF&skuId=" + skuId + "&quantity=1&unitCode=EA"
                            + "&date=2030-06-15&_csrf="
                            + csrf(get(client, base.resolve("/inventory")).body()));
            assertEquals(302, exactRetry.statusCode());
            assertEquals(reservationPath, exactRetry.headers().firstValue("location").orElseThrow());

            String concurrentReservationBody = "reference=QA-RSV-CON&skuId=" + skuId
                    + "&quantity=1&unitCode=EA&date=2030-06-15&_csrf=";
            String firstConcurrentBody = concurrentReservationBody
                    + csrf(get(client, base.resolve("/inventory")).body());
            String secondConcurrentBody = concurrentReservationBody
                    + csrf(get(concurrentClient, base.resolve("/inventory")).body());
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch startTogether = new CountDownLatch(1);
            ExecutorService requests = Executors.newFixedThreadPool(2);
            try {
                Future<HttpResponse<String>> firstRequest = requests.submit(() -> postAfterBarrier(
                        client, base.resolve("/inventory/reservations"), firstConcurrentBody, ready, startTogether));
                Future<HttpResponse<String>> secondRequest = requests.submit(() -> postAfterBarrier(
                        concurrentClient, base.resolve("/inventory/reservations"), secondConcurrentBody,
                        ready, startTogether));
                assertTrue(ready.await(5, TimeUnit.SECONDS), "both reservation retries should be ready");
                startTogether.countDown();
                HttpResponse<String> firstResponse = firstRequest.get(10, TimeUnit.SECONDS);
                HttpResponse<String> secondResponse = secondRequest.get(10, TimeUnit.SECONDS);
                assertEquals(302, firstResponse.statusCode());
                assertEquals(302, secondResponse.statusCode());
                concurrentReservationPath = firstResponse.headers().firstValue("location").orElseThrow();
                assertEquals(concurrentReservationPath,
                        secondResponse.headers().firstValue("location").orElseThrow());
                assertTrue(get(client, base.resolve(concurrentReservationPath)).body().contains("ACTIVE"));
            } finally {
                startTogether.countDown();
                requests.shutdownNow();
                assertTrue(requests.awaitTermination(5, TimeUnit.SECONDS),
                        "concurrent reservation requests should terminate");
            }

            HttpResponse<String> reservationPage = get(client, base.resolve(reservationPath));
            assertTrue(reservationPage.body().contains("ACTIVE"), reservationPage.body());
            assertEquals(302, post(client, base.resolve(reservationPath + "/release"),
                    "reason=Demand+cancelled&_csrf=" + csrf(reservationPage.body())).statusCode());
            reservationPage = get(client, base.resolve(reservationPath));
            inventory = get(client, base.resolve("/inventory"));
            assertEquals(302, post(client, base.resolve(reservationPath + "/release"),
                    "reason=Demand+cancelled&_csrf=" + csrf(inventory.body())).statusCode());
            reservationPage = get(client, base.resolve(reservationPath));
            assertTrue(reservationPage.body().contains("RELEASED"), reservationPage.body());
            assertEquals(302, post(client, base.resolve(reservationPath + "/fulfill"),
                    "_csrf=" + csrf(inventory.body())).statusCode());
            reservationPage = get(client, base.resolve(reservationPath));
            assertTrue(reservationPage.body().contains("RELEASED"), reservationPage.body());

            dashboard = get(client, base.resolve("/"));
            assertEquals(302, post(client, base.resolve("/entity"),
                    "code=QA-RSV-ENTITY&name=Reservation+Second+Entity&currency=USD&_csrf="
                            + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base.resolve("/"));
            otherEntityId = optionId(dashboard.body(), "ks-entity-choice", "QA-RSV-ENTITY");
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=" + otherEntityId + "&_csrf=" + csrf(dashboard.body())).statusCode());

            catalog = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=QA-RSV-F2&name=Second+Reservation+Family&_csrf=" + csrf(catalog.body())).statusCode());
            catalog = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=QA-RSV-C2&name=Second+Reservation+Category&_csrf=" + csrf(catalog.body())).statusCode());
            catalog = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf=" + csrf(catalog.body())).statusCode());
            catalog = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=QA-RSV-2&name=Second+Entity+Reservation+Part&familyCode=QA-RSV-F2"
                            + "&categoryCode=QA-RSV-C2&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalog.body())).statusCode());
            catalog = get(client, base.resolve("/catalog?text=QA-RSV-2"));
            Matcher otherSkuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalog.body());
            assertTrue(otherSkuMatcher.find(), catalog.body());
            String otherSkuId = otherSkuMatcher.group(1);
            HttpResponse<String> otherSku = get(client, base.resolve("/catalog/sku/" + otherSkuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + otherSkuId + "&status=ACTIVE&_csrf=" + csrf(otherSku.body())).statusCode());

            inventory = get(client, base.resolve("/inventory"));
            assertEquals(302, post(client, base.resolve("/inventory/warehouses"),
                    "code=QA-RSV-WH&name=Second+Reservation+Warehouse&_csrf="
                            + csrf(inventory.body())).statusCode());
            inventory = get(client, base.resolve("/inventory"));
            String otherWarehouseId = optionId(inventory.body(), "newBinWarehouse");
            assertEquals(302, post(client, base.resolve("/inventory/bins"),
                    "warehouseId=" + otherWarehouseId + "&code=QA-RSV-BIN&name=Second+Reservation+Bin&_csrf="
                            + csrf(inventory.body())).statusCode());
            inventory = get(client, base.resolve("/inventory"));
            String otherBinId = optionId(inventory.body(), "receiptBin");
            HttpResponse<String> otherReceipt = post(client, base.resolve("/inventory/receipts"),
                    "reference=QA-RSV-RCV&binId=" + otherBinId + "&date=2030-06-15"
                            + "&description=Second+entity+opening&skuId=" + otherSkuId
                            + "&quantity=1&unitCode=EA&unitCost=4&_csrf=" + csrf(inventory.body()));
            assertEquals(302, otherReceipt.statusCode());
            String otherReceiptPath = otherReceipt.headers().firstValue("location").orElseThrow();
            HttpResponse<String> otherReceiptPage = get(client, base.resolve(otherReceiptPath));
            assertEquals(302, post(client, base.resolve(otherReceiptPath + "/post"),
                    "_csrf=" + csrf(otherReceiptPage.body())).statusCode());
            inventory = get(client, base.resolve("/inventory"));
            HttpResponse<String> otherEntityReservation = post(client, base.resolve("/inventory/reservations"),
                    "reference=QA-RSV-REF&skuId=" + otherSkuId + "&quantity=1&unitCode=EA"
                            + "&date=2030-06-15&_csrf=" + csrf(inventory.body()));
            assertEquals(302, otherEntityReservation.statusCode());
            otherEntityReservationPath = otherEntityReservation.headers().firstValue("location").orElseThrow();
            HttpResponse<String> otherEntityReservationPage = get(client, base.resolve(otherEntityReservationPath));
            assertTrue(otherEntityReservationPage.body().contains("QA-RSV-2"), otherEntityReservationPage.body());
            assertTrue(otherEntityReservationPage.body().contains("ACTIVE"), otherEntityReservationPage.body());
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base.resolve("/"));
            assertEquals(302, post(client, base.resolve("/entity/select"),
                    "id=" + otherEntityId + "&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> otherEntityPersisted = get(client, base.resolve(otherEntityReservationPath));
            assertTrue(otherEntityPersisted.body().contains("QA-RSV-2"), otherEntityPersisted.body());
            assertTrue(otherEntityPersisted.body().contains("ACTIVE"), otherEntityPersisted.body());

            awaitServer(concurrentClient, base, server);
            HttpResponse<String> persisted = get(concurrentClient, base.resolve(reservationPath));
            assertTrue(persisted.body().contains("RELEASED"), persisted.body());
            assertTrue(persisted.body().contains("QA-RSV-1"), persisted.body());
            assertTrue(get(concurrentClient, base.resolve(concurrentReservationPath)).body().contains("ACTIVE"));
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises supplier blocking, purchase approval, return reversal, viewer denial and restart persistence.
     * @throws Exception if the module-path process or HTTP exchange fails
     */
    @Test
    void procurementReceiptPersistsAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("procurement-server.log");
        Process server = start(port, log);
        String orderId;
        String receiptId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("Procurement and suppliers"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> accounts = get(client, base.resolve("/crm/accounts"));
            assertEquals(302, post(client, base.resolve("/crm/accounts/create"),
                    "reference=PROC-ACCEPT&name=Procurement+Supplier&type=ORGANIZATION"
                            + "&supplierIdentifier=PROC-VENDOR&_csrf=" + csrf(accounts.body())).statusCode());

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=PROC-ACCEPT&name=Procurement+Parts&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=PROC-ACCEPT&name=Procurement+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=PROC-ACCEPT-1&name=Procurement+Part&familyCode=PROC-ACCEPT"
                            + "&categoryCode=PROC-ACCEPT&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog?text=PROC-ACCEPT-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            String skuId = skuMatcher.group(1);
            HttpResponse<String> skuPage = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> procurementPage = get(client, base.resolve("/procurement"));
            assertEquals(200, procurementPage.statusCode());
            assertTrue(procurementPage.body().contains("Supplier eligibility"));
            String supplierId = optionId(procurementPage.body(), "contractSupplier");
            assertEquals(302, post(client, base.resolve("/procurement/suppliers/" + supplierId + "/block"),
                    "blocked=true&reason=Acceptance+block&_csrf=" + csrf(procurementPage.body())).statusCode());
            procurementPage = get(client, base.resolve("/procurement"));
            assertTrue(procurementPage.body().contains("BLOCKED"));
            assertEquals(302, post(client, base.resolve("/procurement/orders"),
                    "reference=PROC-DENIED&supplierId=" + supplierId + "&currency=EUR&orderDate=2030-06-15"
                            + "&skuId=" + skuId + "&quantity=2&unitCode=EA&unitPrice=4"
                            + "&description=Acceptance&_csrf=" + csrf(procurementPage.body())).statusCode());
            assertTrue(get(client, base.resolve("/procurement")).body()
                    .contains("blocked from new procurement commitments"));
            procurementPage = get(client, base.resolve("/procurement"));
            assertEquals(302, post(client, base.resolve("/procurement/suppliers/" + supplierId + "/block"),
                    "blocked=false&reason=Acceptance+unblock&_csrf=" + csrf(procurementPage.body())).statusCode());

            procurementPage = get(client, base.resolve("/procurement"));
            assertEquals(302, post(client, base.resolve("/procurement/orders"),
                    "reference=PROC-PO-1&supplierId=" + supplierId + "&currency=EUR&orderDate=2030-06-15"
                            + "&skuId=" + skuId + "&quantity=2&unitCode=EA&unitPrice=4"
                            + "&description=Acceptance&_csrf=" + csrf(procurementPage.body())).statusCode());
            procurementPage = get(client, base.resolve("/procurement"));
            Matcher orderMatcher = Pattern.compile("href=\"/procurement/orders/(\\d+)\"")
                    .matcher(procurementPage.body());
            assertTrue(orderMatcher.find(), procurementPage.body());
            orderId = orderMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/procurement/orders/" + orderId + "/submit"),
                    "_csrf=" + csrf(procurementPage.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/personas"),
                    "id=qa-procurement-approver&name=Procurement+Approver&role=ADMIN&_csrf="
                            + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=qa-procurement-approver&_csrf=" + csrf(dashboard.body())).statusCode());
            procurementPage = get(client, base.resolve("/procurement"));
            assertEquals(302, post(client, base.resolve("/procurement/orders/" + orderId + "/decision"),
                    "decision=APPROVE&note=Acceptance+approval&_csrf="
                            + csrf(procurementPage.body())).statusCode());
            HttpResponse<String> orderPage = get(client, base.resolve("/procurement/orders/" + orderId));
            assertTrue(orderPage.body().contains("APPROVED"), orderPage.body());
            assertEquals(302, post(client, base.resolve("/procurement/orders/" + orderId + "/acknowledge"),
                    "supplierReference=PROC-ACK&acknowledgedOn=2030-06-15&_csrf="
                            + csrf(orderPage.body())).statusCode());
            orderPage = get(client, base.resolve("/procurement/orders/" + orderId));
            assertTrue(orderPage.body().contains("ACKNOWLEDGED"), orderPage.body());
            assertEquals(302, post(client, base.resolve("/procurement/orders/" + orderId + "/amend"),
                    "lineNumber=1&quantity=3&unitPrice=4&reason=Acceptance+adjustment&_csrf="
                            + csrf(orderPage.body())).statusCode());
            orderPage = get(client, base.resolve("/procurement/orders/" + orderId));
            assertTrue(orderPage.body().contains("Acceptance adjustment"), orderPage.body());
            assertTrue(orderPage.body().contains("2.000000 to 3.000000"), orderPage.body());
            assertEquals(302, post(client, base.resolve("/procurement/orders/" + orderId + "/receipts"),
                    "sourceKey=PROC-DELIVERY-1&reference=PROC-RCV-1&receivedOn=2030-06-16"
                            + "&orderLineNumber=1&quantity=3&unitCode=EA&_csrf="
                            + csrf(orderPage.body())).statusCode());
            orderPage = get(client, base.resolve("/procurement/orders/" + orderId));
            assertTrue(orderPage.body().contains("RECEIVED"));
            assertTrue(orderPage.body().contains("3.000000"));

            procurementPage = get(client, base.resolve("/procurement?text=PROC-RCV-1"));
            Matcher receiptMatcher = Pattern.compile("href=\"/procurement/receipts/(\\d+)\"")
                    .matcher(procurementPage.body());
            assertTrue(receiptMatcher.find(), procurementPage.body());
            receiptId = receiptMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/procurement/receipts/" + receiptId + "/returns"),
                    "lineNumber=1&reference=PROC-RETURN-1&quantity=1&returnedOn=2030-06-17"
                            + "&reason=Entered+in+error&_csrf=" + csrf(procurementPage.body())).statusCode());
            procurementPage = get(client, base.resolve("/procurement?text=PROC-RETURN-1"));
            Matcher returnMatcher = Pattern.compile("action=\"/procurement/returns/(\\d+)/reverse\"")
                    .matcher(procurementPage.body());
            assertTrue(returnMatcher.find(), procurementPage.body());
            String returnId = returnMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/procurement/returns/" + returnId + "/reverse"),
                    "reference=PROC-RETURN-REV-1&reversedOn=2030-06-18&reason=Entered+in+error&_csrf="
                            + csrf(procurementPage.body())).statusCode());
            procurementPage = get(client, base.resolve("/procurement?text=PROC-RETURN-REV-1"));
            assertTrue(procurementPage.body().contains("PROC-RETURN-1"));
            assertTrue(procurementPage.body().contains("REVERSED"));
            assertReturnedQuantity(get(client, base.resolve("/procurement/orders/" + orderId)).body(),
                    1, "0.000000");

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            procurementPage = get(client, base.resolve("/procurement?text=PROC-RCV-1"));
            assertTrue(procurementPage.body().contains("PROC-RCV-1"));
            assertEquals(302, post(client, base.resolve("/procurement/suppliers/" + supplierId + "/block"),
                    "blocked=true&reason=Viewer+must+not+block&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            procurementPage = get(client, base.resolve("/procurement"));
            assertTrue(procurementPage.body().contains("ACTIVE"), procurementPage.body());
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> restartedDashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(restartedDashboard.body())).statusCode());
            HttpResponse<String> procurementPage = get(client, base.resolve("/procurement?text=PROC-RCV-1"));
            assertEquals(200, procurementPage.statusCode());
            assertTrue(procurementPage.body().contains("PROC-RCV-1"));
            assertTrue(get(client, base.resolve("/procurement/orders/" + orderId)).body().contains("RECEIVED"));
            procurementPage = get(client, base.resolve("/procurement?text=PROC-RETURN-REV-1"));
            assertTrue(procurementPage.body().contains("PROC-RETURN-1"));
            assertTrue(procurementPage.body().contains("REVERSED"));
            assertReturnedQuantity(get(client, base.resolve("/procurement/orders/" + orderId)).body(),
                    1, "0.000000");
            assertEquals(302, post(client, base.resolve("/procurement/receipts/" + receiptId + "/returns"),
                    "lineNumber=1&reference=PROC-RETURN-RETRY-1&quantity=3&returnedOn=2030-06-19"
                            + "&reason=Replacement+return&_csrf=" + csrf(procurementPage.body())).statusCode());
            procurementPage = get(client, base.resolve("/procurement?text=PROC-RETURN-RETRY-1"));
            assertTrue(procurementPage.body().contains("PROC-RETURN-RETRY-1"));
            assertTrue(procurementPage.body().contains("RECORDED"));
            assertReturnedQuantity(get(client, base.resolve("/procurement/orders/" + orderId)).body(),
                    1, "3.000000");
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises priced quotation review, credit gating, acceptance, partial eligibility and restart.
     * @throws Exception if the module-path process or HTTP exchange fails
     */
    @Test
    void quotationAcceptanceAndEligibilityPersistAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("quotations-server.log");
        Process server = start(port, log);
        String quoteId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("Customer quotations"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> accounts = get(client, base.resolve("/crm/accounts"));
            assertEquals(302, post(client, base.resolve("/crm/accounts/create"),
                    "reference=QUOTE-ACCEPT&name=Quotation+Customer&type=ORGANIZATION"
                            + "&customerIdentifier=QUOTE-CUSTOMER&_csrf=" + csrf(accounts.body())).statusCode());
            accounts = get(client, base.resolve("/crm/accounts?text=QUOTE-ACCEPT"));
            Matcher accountMatcher = Pattern.compile("href=\"/crm/accounts/(\\d+)\"").matcher(accounts.body());
            assertTrue(accountMatcher.find(), accounts.body());
            String accountId = accountMatcher.group(1);
            HttpResponse<String> accountPage = get(client, base.resolve("/crm/accounts/" + accountId));

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=QUOTE-ACCEPT&name=Quotation+Acceptance&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=QUOTE-ACCEPT&name=Quotation+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=QUOTE-ACCEPT-1&name=Quotation+Part&familyCode=QUOTE-ACCEPT"
                            + "&categoryCode=QUOTE-ACCEPT&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog?text=QUOTE-ACCEPT-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            String skuId = skuMatcher.group(1);
            HttpResponse<String> skuPage = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books"),
                    "code=QUOTE-ACCEPT&name=Quotation+Acceptance+Book&channel=B2C&currency=EUR"
                            + "&markupPercent=0&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            Matcher bookMatcher = Pattern.compile("Draft price book created \\(ID (\\d+)\\)\\.")
                    .matcher(pricingPage.body());
            assertTrue(bookMatcher.find(), pricingPage.body());
            String priceBookId = bookMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/pricing/books/item"),
                    "priceBookId=" + priceBookId + "&skuId=" + skuId + "&unitPrice=25"
                            + "&taxCategoryCode=STANDARD&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books/status"),
                    "id=" + priceBookId + "&status=ACTIVE&_csrf=" + csrf(pricingPage.body())).statusCode());

            HttpResponse<String> quotationPage = get(client, base.resolve("/quotations"));
            String futureDate = java.time.LocalDate.now().plusDays(10).toString();
            assertEquals(302, post(client, base.resolve("/quotations"),
                    "reference=QUOTE-ACCEPT-1&accountId=" + accountId + "&validThrough=" + futureDate
                            + "&priceBookId=" + priceBookId + "&countryCode=DE&selectedAlternative=BASE"
                            + "&alternativeCodes=BASE&alternativeNames=Standard&skuIds=" + skuId
                            + "&quantities=2&unitCodes=EA&optionalFlags=false&leadDays=7&unitCosts=10&_csrf="
                            + csrf(quotationPage.body())).statusCode());
            quotationPage = get(client, base.resolve("/quotations?text=QUOTE-ACCEPT-1"));
            Matcher quoteMatcher = Pattern.compile("href=\"/quotations/(\\d+)\"").matcher(quotationPage.body());
            assertTrue(quoteMatcher.find(), quotationPage.body());
            quoteId = quoteMatcher.group(1);
            HttpResponse<String> detail = get(client, base.resolve("/quotations/" + quoteId));
            assertTrue(detail.body().contains("59.50"), detail.body());
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/submit"),
                    "revision=1&_csrf=" + csrf(detail.body())).statusCode());
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/decision"),
                    "revision=1&decision=APPROVE&note=&_csrf=" + csrf(detail.body())).statusCode());
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertTrue(detail.body().contains("CRM credit review must be APPROVED"), detail.body());
            assertEquals(302, post(client, base.resolve("/crm/accounts/credit"),
                    "id=" + accountId + "&status=APPROVED&_csrf=" + csrf(accountPage.body())).statusCode());
            accountPage = get(client, base.resolve("/crm/accounts/" + accountId));
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/decision"),
                    "revision=1&decision=APPROVE&note=&_csrf=" + csrf(detail.body())).statusCode());
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertTrue(detail.body().contains("CRM credit snapshot</dt><dd class=\"col-sm-9\">APPROVED"), detail.body());
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/revisions"),
                    "validThrough=" + futureDate + "&priceBookId=" + priceBookId + "&countryCode=DE"
                            + "&selectedAlternative=BASE&alternativeCodes=BASE&alternativeNames=Standard"
                            + "&skuIds=" + skuId + "&quantities=3&unitCodes=EA&optionalFlags=false"
                            + "&leadDays=14&unitCosts=10&_csrf=" + csrf(detail.body())).statusCode());
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertEquals(200, detail.statusCode(), detail.body());
            assertTrue(detail.body().contains("Revision diff (previous snapshot vs current)"), detail.body());
            assertTrue(detail.body().contains("89.25"), detail.body());
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/submit"),
                    "revision=2&_csrf=" + csrf(detail.body())).statusCode());
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/decision"),
                    "revision=2&decision=APPROVE&note=&_csrf=" + csrf(detail.body())).statusCode());
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/accept"),
                    "revision=2&alternativeCode=BASE&optionalLineNumbers=&_csrf="
                            + csrf(detail.body())).statusCode());
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertTrue(detail.body().contains("Accepted snapshot"), detail.body());
            assertTrue(detail.body().contains("No Sales order or Inventory reservation is created"), detail.body());
            assertTrue(detail.body().contains("89.25"), detail.body());
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/conversions"),
                    "reference=QUOTE-ELIGIBLE-1&lineNumbers=1&quantities=1&_csrf="
                            + csrf(detail.body())).statusCode());
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertTrue(detail.body().contains("QUOTE-ELIGIBLE-1"), detail.body());
            assertTrue(detail.body().contains("ELIGIBLE"), detail.body());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            assertTrue(get(client, base.resolve("/quotations/" + quoteId)).body().contains("QUOTE-ACCEPT-1"));
            detail = get(client, base.resolve("/quotations/" + quoteId));
            assertEquals(302, post(client, base.resolve("/quotations/" + quoteId + "/conversions"),
                    "reference=QUOTE-VIEWER-DENIED&lineNumbers=1&quantities=1&_csrf="
                            + csrf(dashboard.body())).statusCode());
            assertTrue(get(client, base.resolve("/quotations/" + quoteId))
                    .body().contains("Only administrators may change quotation records."));
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            awaitServer(client, base, server);
            HttpResponse<String> detail = get(client, base.resolve("/quotations/" + quoteId));
            assertEquals(200, detail.statusCode());
            assertTrue(detail.body().contains("Accepted snapshot"), detail.body());
            assertTrue(detail.body().contains("QUOTE-ELIGIBLE-1"), detail.body());
            assertTrue(get(client, base.resolve("/quotations?text=QUOTE-ACCEPT-1"))
                    .body().contains("QUOTE-ACCEPT-1"));
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises administrator draft review, viewer denial, posting, reports and persistence through
     * the packaged named-module application.
     * @throws Exception if the module-path process or HTTP exchange fails
     */
    @Test
    void accountingJournalPostsAndPersistsAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("accounting-server.log");
        Process server = start(port, log);
        String journalId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("General ledger"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/fiscal-period"),
                    "name=ACCEPT-FY30&startsOn=2030-01-01&endsOn=2030-12-31&_csrf="
                            + csrf(dashboard.body())).statusCode());
            HttpResponse<String> ledger = get(client, base.resolve("/accounting"));
            assertEquals(200, ledger.statusCode());
            assertTrue(ledger.body().contains("Chart of accounts"));
            String lines = URLEncoder.encode("1:25.00:0:Cash;9:0:25.00:Sales",
                    StandardCharsets.UTF_8);
            HttpResponse<String> created = post(client, base.resolve("/accounting/journals"),
                    "reference=ACCEPT-GL&sourceType=MANUAL&sourceReference=ACCEPT-GL"
                            + "&date=2030-06-15&description=Acceptance+income&lines=" + lines
                            + "&_csrf=" + csrf(ledger.body()));
            assertEquals(302, created.statusCode());
            URI detailUri = base.resolve(created.headers().firstValue("location").orElseThrow());
            Matcher idMatcher = Pattern.compile("/accounting/journal/(\\d+)$").matcher(detailUri.getPath());
            assertTrue(idMatcher.find());
            journalId = idMatcher.group(1);
            HttpResponse<String> draftPage = get(client, detailUri);
            assertTrue(draftPage.body().contains("DRAFT"));

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> viewerJournal = get(client, detailUri);
            assertEquals(302, post(client, base.resolve("/accounting/journals/" + journalId + "/post"),
                    "_csrf=" + csrf(viewerJournal.body())).statusCode());
            viewerJournal = get(client, detailUri);
            assertTrue(viewerJournal.body().contains("Only administrators may change accounting records."));
            assertTrue(viewerJournal.body().contains("DRAFT"));

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> adminJournal = get(client, detailUri);
            assertEquals(302, post(client, base.resolve("/accounting/journals/" + journalId + "/post"),
                    "_csrf=" + csrf(adminJournal.body())).statusCode());
            HttpResponse<String> postedJournal = get(client, detailUri);
            assertTrue(postedJournal.body().contains("POSTED"), postedJournal.body());
            HttpResponse<String> report = get(client, base.resolve(
                    "/accounting/reports?startsOn=2030-01-01&endsOn=2030-12-31"));
            assertEquals(200, report.statusCode());
            assertTrue(report.body().contains("25.00"), report.body());
            assertTrue(report.body().contains("Current period earnings"));
            HttpResponse<String> csv = get(client, base.resolve(
                    "/accounting/reports.csv?report=trial-balance&endsOn=2030-12-31"));
            assertEquals(200, csv.statusCode());
            assertTrue(csv.headers().firstValue("content-type").orElse("").contains("text/csv"));
            assertTrue(csv.headers().firstValue("content-type").orElse("").contains("charset=UTF-8"));
            assertTrue(csv.headers().firstValue("content-disposition").orElse("").contains("attachment"));
            assertTrue(csv.body().contains(
                    "TOTAL,1,\"EUR\",\"2030-12-31\",,,\"Totals\",,25.00,25.00,25.00,25.00"), csv.body());
            assertEquals(200, get(client, base.resolve("/accounting/consolidation")).statusCode());
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            awaitServer(client, base, server);
            HttpResponse<String> journal = get(client, base.resolve("/accounting/journal/" + journalId));
            assertEquals(200, journal.statusCode());
            assertTrue(journal.body().contains("POSTED"));
            assertTrue(get(client, base.resolve(
                    "/accounting/reports?startsOn=2030-01-01&endsOn=2030-12-31")).body().contains("25.00"));
            HttpResponse<String> csv = get(client, base.resolve(
                    "/accounting/reports.csv?report=trial-balance&endsOn=2030-12-31"));
            assertEquals(200, csv.statusCode());
            assertTrue(csv.headers().firstValue("content-disposition").orElse("").contains("attachment"));
            assertTrue(csv.body().contains(
                    "TOTAL,1,\"EUR\",\"2030-12-31\",,,\"Totals\",,25.00,25.00,25.00,25.00"), csv.body());
        } finally {
            stop(server);
        }
    }

    /**
     * Audits accounting batch source-key replay, conflicting payload rejection and atomic rollback.
     * @throws Exception if the child process or HTTP exchange fails
     */
    @Test
    void accountingBatchSourceKeysReplayExactlyAndRollbackAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("accounting-source-key-server.log");
        Process server = start(port, log);
        String batchPath;
        String journals =
                "QA-J1|BATCH-ITEM|QA-ITEM-1|Cash receipt|1:10.00:0:Cash;"
                        + "9:0:10.00:Revenue";
        String exact =
                "reference=QA-BATCH-1&sourceType=BATCH-QA&sourceReference=QA-BATCH-SOURCE-1"
                        + "&date=2030-06-15&description=QA+source+replay&journals="
                        + URLEncoder.encode(journals, StandardCharsets.UTF_8);
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/fiscal-period"),
                    "name=QA-SOURCE-FY30&startsOn=2030-01-01&endsOn=2030-12-31&_csrf="
                            + csrf(dashboard.body())).statusCode());

            HttpResponse<String> accounting = get(client, base.resolve("/accounting"));
            HttpResponse<String> created = post(client, base.resolve("/accounting/batches"),
                    exact + "&_csrf=" + csrf(accounting.body()));
            assertEquals(302, created.statusCode());
            batchPath = created.headers().firstValue("location").orElseThrow();
            assertTrue(batchPath.startsWith("/accounting/batch/"), batchPath);

            HttpResponse<String> exactRetry = post(client, base.resolve("/accounting/batches"),
                    exact + "&_csrf=" + csrf(get(client, base.resolve("/accounting")).body()));
            assertEquals(302, exactRetry.statusCode());
            assertEquals(batchPath, exactRetry.headers().firstValue("location").orElseThrow());
            HttpResponse<String> batch = get(client, base.resolve(batchPath));
            assertTrue(batch.body().contains("QA-BATCH-1"), batch.body());
            assertTrue(batch.body().contains("BATCH-QA/QA-BATCH-SOURCE-1"), batch.body());
            assertTrue(batch.body().contains("QA-J1"), batch.body());

            accounting = get(client, base.resolve("/accounting"));
            String changed =
                    "reference=QA-BATCH-1&sourceType=BATCH-QA&sourceReference=QA-BATCH-SOURCE-1"
                            + "&date=2030-06-15&description=Changed+source+payload&journals="
                            + URLEncoder.encode(journals, StandardCharsets.UTF_8);
            assertEquals(302, post(client, base.resolve("/accounting/batches"),
                    changed + "&_csrf=" + csrf(accounting.body())).statusCode());
            HttpResponse<String> conflict = get(client, base.resolve("/accounting"));
            assertTrue(conflict.body().contains(
                    "The batch source reference already exists with different content."),
                    conflict.body());

            accounting = get(client, base.resolve("/accounting"));
            String rollbackJournals =
                    "QA-ROLLBACK-J1|BATCH-ITEM|QA-ROLLBACK-1|Valid journal|1:5.00:0:Cash;"
                            + "9:0:5.00:Revenue"
                            + "\nQA-ROLLBACK-J2|BATCH-ITEM|QA-ROLLBACK-2|Invalid journal"
                            + "|999999:5.00:0:Missing;9:0:5.00:Revenue";
            String rollback =
                    "reference=QA-BATCH-ROLLBACK&sourceType=BATCH-QA"
                            + "&sourceReference=QA-BATCH-ROLLBACK-SOURCE"
                            + "&date=2030-06-15&description=Atomic+rollback&journals="
                            + URLEncoder.encode(rollbackJournals, StandardCharsets.UTF_8);
            assertEquals(302, post(client, base.resolve("/accounting/batches"),
                    rollback + "&_csrf=" + csrf(accounting.body())).statusCode());
            HttpResponse<String> rolledBack =
                    get(client, base.resolve("/accounting?batchText=QA-BATCH-ROLLBACK"));
            assertFalse(rolledBack.body().contains("QA-BATCH-ROLLBACK-SOURCE"),
                    rolledBack.body());
            assertFalse(rolledBack.body().contains("QA-ROLLBACK-J1"),
                    rolledBack.body());
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> restarted = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(restarted.body())).statusCode());

            HttpResponse<String> accounting = get(client, base.resolve("/accounting"));
            HttpResponse<String> retry = post(client, base.resolve("/accounting/batches"),
                    exact + "&_csrf=" + csrf(accounting.body()));
            assertEquals(302, retry.statusCode());
            assertEquals(batchPath, retry.headers().firstValue("location").orElseThrow());
            HttpResponse<String> persisted = get(client, base.resolve(batchPath));
            assertTrue(persisted.body().contains("QA-BATCH-1"), persisted.body());
            assertTrue(persisted.body().contains("BATCH-QA/QA-BATCH-SOURCE-1"), persisted.body());
            assertTrue(persisted.body().contains("QA-J1"), persisted.body());
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises direct-order entry, credit hold/release, entity session roles and restart persistence.
     * @throws Exception if the named-module process or HTTP exchange fails
     */
    @Test
    void salesOrderPersistsAcrossRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("sales-server.log");
        Process server = start(port, log);
        String customerId;
        String orderId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("Sales orders"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> accounts = get(client, base.resolve("/crm/accounts"));
            HttpResponse<String> customerCreated = post(client, base.resolve("/crm/accounts/create"),
                    "reference=SALES-ACCEPT-CUSTOMER&name=Sales+Acceptance+Customer"
                            + "&type=ORGANIZATION&customerIdentifier=SALES-ACCEPT-CUST&_csrf="
                            + csrf(accounts.body()));
            assertEquals(302, customerCreated.statusCode());
            URI customerUri = base.resolve(customerCreated.headers().firstValue("location").orElseThrow());
            Matcher customerMatcher = Pattern.compile("/crm/accounts/(\\d+)$").matcher(customerUri.getPath());
            assertTrue(customerMatcher.find());
            customerId = customerMatcher.group(1);

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=SALES-ACCEPT&name=Sales+Acceptance&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=SALES-ACCEPT&name=Sales+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=SALES-ACCEPT-1&name=Sales+Acceptance+Pump&familyCode=SALES-ACCEPT"
                            + "&categoryCode=SALES-ACCEPT&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog?text=SALES-ACCEPT-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            String skuId = skuMatcher.group(1);
            HttpResponse<String> skuPage = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books"),
                    "code=SALES-ACCEPT&name=Sales+Acceptance+Book&channel=B2C&currency=EUR"
                            + "&markupPercent=0&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            Matcher bookMatcher = Pattern.compile("Draft price book created \\(ID (\\d+)\\)\\.")
                    .matcher(pricingPage.body());
            assertTrue(bookMatcher.find(), pricingPage.body());
            String priceBookId = bookMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/pricing/books/item"),
                    "priceBookId=" + priceBookId + "&skuId=" + skuId + "&unitPrice=80.123"
                            + "&taxCategoryCode=STANDARD&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books/status"),
                    "id=" + priceBookId + "&status=ACTIVE&_csrf=" + csrf(pricingPage.body())).statusCode());

            HttpResponse<String> salesPage = get(client, base.resolve("/sales"));
            HttpResponse<String> created = post(client, base.resolve("/sales/orders"),
                    "reference=SALES-ACCEPT-ORDER&accountId=" + customerId + "&priceBookId=" + priceBookId
                            + "&orderDate=2030-06-15&countryCode=DE&skuId=" + skuId + "&quantity=2"
                            + "&negotiatedUnitPrice=&negotiationReason=&skuId=&quantity="
                            + "&negotiatedUnitPrice=&negotiationReason=&skuId=&quantity="
                            + "&negotiatedUnitPrice=&negotiationReason=&_csrf=" + csrf(salesPage.body()));
            assertEquals(302, created.statusCode());
            URI orderUri = base.resolve(created.headers().firstValue("location").orElseThrow());
            Matcher orderMatcher = Pattern.compile("/sales/orders/(\\d+)$").matcher(orderUri.getPath());
            assertTrue(orderMatcher.find());
            orderId = orderMatcher.group(1);
            HttpResponse<String> orderPage = get(client, orderUri);
            assertTrue(orderPage.body().contains("190.69"), orderPage.body());
            assertEquals(302, post(client, base.resolve("/sales/orders/" + orderId + "/submit"),
                    "_csrf=" + csrf(orderPage.body())).statusCode());
            orderPage = get(client, orderUri);
            assertTrue(orderPage.body().contains("On hold"), orderPage.body());

            HttpResponse<String> customerPage = get(client, customerUri);
            assertEquals(302, post(client, base.resolve("/crm/accounts/credit"),
                    "id=" + customerId + "&status=APPROVED&_csrf=" + csrf(customerPage.body())).statusCode());
            orderPage = get(client, orderUri);
            assertEquals(302, post(client, base.resolve("/sales/orders/" + orderId + "/release-hold"),
                    "reason=CRM+credit+approved&_csrf=" + csrf(orderPage.body())).statusCode());
            orderPage = get(client, orderUri);
            assertTrue(orderPage.body().contains("Open"), orderPage.body());
            assertTrue(orderPage.body().contains("CRM credit approved"), orderPage.body());

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            orderPage = get(client, orderUri);
            assertEquals(302, post(client, base.resolve("/sales/orders/" + orderId + "/cancel"),
                    "reason=Viewer+must+not+cancel&_csrf=" + csrf(dashboard.body())).statusCode());
            orderPage = get(client, orderUri);
            assertTrue(orderPage.body().contains("Open"), orderPage.body());
            assertTrue(orderPage.body().contains("Only administrators may change sales records."));
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            awaitServer(client, base, server);
            HttpResponse<String> persisted = get(client, base.resolve("/sales/orders/" + orderId));
            assertEquals(200, persisted.statusCode());
            assertTrue(persisted.body().contains("SALES-ACCEPT-ORDER"));
            assertTrue(persisted.body().contains("Open"));
            assertTrue(persisted.body().contains("CRM credit approved"));
            assertTrue(get(client, base.resolve("/sales?text=SALES-ACCEPT-ORDER"))
                    .body().contains("SALES-ACCEPT-ORDER"));
        } finally {
            stop(server);
        }
    }

    /**
     * Exercises B2C catalog, authoritative review, idempotent checkout and history across a restart.
     * @throws Exception if the named-module process or HTTP exchange fails
     */
    @Test
    void storefrontCheckoutPersistsWithoutPostingOrReserving() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("storefront-server.log");
        LocalDate receiptDate = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        Process server = start(port, log);
        String skuId;
        String priceBookId;
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertTrue(dashboard.body().contains("Online Store"));
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());

            HttpResponse<String> catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/families"),
                    "code=SF-ACCEPT&name=Storefront+Acceptance&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/categories"),
                    "code=SF-ACCEPT&name=Storefront+Category&_csrf=" + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/units"),
                    "code=EA&name=Each&dimension=COUNT&factorToBase=1&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog"));
            assertEquals(302, post(client, base.resolve("/catalog/products"),
                    "sku=SF-ACCEPT-1&name=Storefront+Acceptance+Pump&familyCode=SF-ACCEPT"
                            + "&categoryCode=SF-ACCEPT&unitCode=EA&trackingPolicy=BULK&_csrf="
                            + csrf(catalogPage.body())).statusCode());
            catalogPage = get(client, base.resolve("/catalog?text=SF-ACCEPT-1"));
            Matcher skuMatcher = Pattern.compile("href=\"/catalog/sku/(\\d+)\"").matcher(catalogPage.body());
            assertTrue(skuMatcher.find(), catalogPage.body());
            skuId = skuMatcher.group(1);
            HttpResponse<String> skuPage = get(client, base.resolve("/catalog/sku/" + skuId));
            assertEquals(302, post(client, base.resolve("/catalog/sku/lifecycle"),
                    "id=" + skuId + "&status=ACTIVE&_csrf=" + csrf(skuPage.body())).statusCode());

            HttpResponse<String> publicationList = get(client, base.resolve("/catalog/publications"));
            HttpResponse<String> createdPublication = post(client, base.resolve("/catalog/publications"),
                    "code=SF-ACCEPT&name=Storefront+Acceptance&channel=B2C&_csrf="
                            + csrf(publicationList.body()));
            assertEquals(302, createdPublication.statusCode());
            URI publicationUri = base.resolve(createdPublication.headers().firstValue("location").orElseThrow());
            Matcher publicationMatcher = Pattern.compile("/catalog/publications/(\\d+)$")
                    .matcher(publicationUri.getPath());
            assertTrue(publicationMatcher.find());
            String publicationId = publicationMatcher.group(1);
            HttpResponse<String> publicationPage = get(client, publicationUri);
            assertEquals(302, post(client, base.resolve("/catalog/publications/include"),
                    "publicationId=" + publicationId + "&skuId=" + skuId
                            + "&_csrf=" + csrf(publicationPage.body())).statusCode());
            publicationPage = get(client, publicationUri);
            assertEquals(302, post(client, base.resolve("/catalog/publications/status"),
                    "publicationId=" + publicationId + "&status=ACTIVE&_csrf="
                            + csrf(publicationPage.body())).statusCode());

            HttpResponse<String> pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books"),
                    "code=SF-ACCEPT&name=Storefront+Acceptance+Book&channel=B2C&currency=EUR"
                            + "&markupPercent=0&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            Matcher bookMatcher = Pattern.compile("Draft price book created \\(ID (\\d+)\\)\\.")
                    .matcher(pricingPage.body());
            assertTrue(bookMatcher.find(), pricingPage.body());
            priceBookId = bookMatcher.group(1);
            assertEquals(302, post(client, base.resolve("/pricing/books/item"),
                    "priceBookId=" + priceBookId + "&skuId=" + skuId + "&unitPrice=25.00"
                            + "&taxCategoryCode=STANDARD&_csrf=" + csrf(pricingPage.body())).statusCode());
            pricingPage = get(client, base.resolve("/pricing"));
            assertEquals(302, post(client, base.resolve("/pricing/books/status"),
                    "id=" + priceBookId + "&status=ACTIVE&_csrf=" + csrf(pricingPage.body())).statusCode());

            HttpResponse<String> inventoryPage = get(client, base.resolve("/inventory"));
            assertEquals(302, post(client, base.resolve("/inventory/warehouses"),
                    "code=SF-WH&name=Storefront+Warehouse&_csrf=" + csrf(inventoryPage.body())).statusCode());
            inventoryPage = get(client, base.resolve("/inventory"));
            String warehouseId = optionId(inventoryPage.body(), "newBinWarehouse");
            assertEquals(302, post(client, base.resolve("/inventory/bins"),
                    "warehouseId=" + warehouseId + "&code=MAIN&name=Main+Bin&_csrf="
                            + csrf(inventoryPage.body())).statusCode());
            inventoryPage = get(client, base.resolve("/inventory"));
            String binId = optionId(inventoryPage.body(), "receiptBin");
            HttpResponse<String> receipt = post(client, base.resolve("/inventory/receipts"),
                    "reference=SF-OPENING&binId=" + binId + "&date=" + receiptDate
                            + "&description=Storefront+opening+stock&skuId=" + skuId
                            + "&quantity=3&unitCode=EA&unitCost=4&_csrf=" + csrf(inventoryPage.body()));
            assertEquals(302, receipt.statusCode());
            URI receiptUri = base.resolve(receipt.headers().firstValue("location").orElseThrow());
            String receiptId = receiptUri.getPath().substring(receiptUri.getPath().lastIndexOf('/') + 1);
            HttpResponse<String> receiptPage = get(client, receiptUri);
            assertEquals(302, post(client, base.resolve("/inventory/receipts/" + receiptId + "/post"),
                    "_csrf=" + csrf(receiptPage.body())).statusCode());

            URI storeUri = base.resolve("/storefront?text=SF-ACCEPT-1");
            HttpResponse<String> store = get(client, storeUri);
            assertEquals(200, store.statusCode());
            assertTrue(store.body().contains("SF-ACCEPT-1"), store.body());
            assertTrue(store.body().contains("3.000000"), store.body());
            assertEquals(302, post(client, base.resolve("/storefront/cart"),
                    "skuId=" + skuId + "&quantity=2&_csrf=" + csrf(store.body())).statusCode());

            URI checkoutUri = base.resolve("/storefront/checkout?priceBookId=" + priceBookId
                    + "&targetCurrency=EUR&countryCode=DE");
            HttpResponse<String> checkoutReview = get(client, checkoutUri);
            assertEquals(200, checkoutReview.statusCode());
            assertTrue(checkoutReview.body().contains("current Pricing quote"), checkoutReview.body());
            assertTrue(checkoutReview.body().contains("50.00 EUR"), checkoutReview.body());
            String checkoutRequest = "requestKey=SF-ACCEPT-CHECKOUT&accountId=&priceBookId=" + priceBookId
                    + "&couponCode=&targetCurrency=EUR&countryCode=DE&outcome=APPROVED&_csrf="
                    + csrf(checkoutReview.body());
            assertEquals(302, post(client, base.resolve("/storefront/checkout/simulate"),
                    checkoutRequest).statusCode());
            HttpResponse<String> history = get(client, base.resolve("/storefront/orders"));
            assertTrue(history.body().contains("APPROVED_PENDING_WORKFLOW"), history.body());
            assertTrue(history.body().contains("no payment was posted"), history.body());
            assertTrue(history.body().contains("SF-ACCEPT-1"), history.body());
            assertEquals(302, post(client, base.resolve("/storefront/checkout/simulate"),
                    checkoutRequest.substring(0, checkoutRequest.lastIndexOf("_csrf="))
                            + "_csrf=" + csrf(history.body())).statusCode());
            history = get(client, base.resolve("/storefront/orders"));
            Matcher checkoutMatches = Pattern.compile("Checkout \\d+").matcher(history.body());
            assertTrue(checkoutMatches.find(), history.body());
            assertFalse(checkoutMatches.find(), "An exact retry must not create another checkout.");
            assertTrue(get(client, storeUri).body().contains("2.000"), "Approved simulation retains its cart.");

            dashboard = get(client, base);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=viewer&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> viewerStore = get(client, storeUri);
            assertEquals(302, post(client, base.resolve("/storefront/cart"),
                    "skuId=" + skuId + "&quantity=1&_csrf=" + csrf(viewerStore.body())).statusCode());
            assertTrue(get(client, storeUri).body().contains("Only the local administrator may change Storefront state."));
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> dashboard = awaitServer(client, base, server);
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(dashboard.body())).statusCode());
            HttpResponse<String> persistedHistory = get(client, base.resolve("/storefront/orders"));
            assertTrue(persistedHistory.body().contains("APPROVED_PENDING_WORKFLOW"), persistedHistory.body());
            assertTrue(persistedHistory.body().contains("SF-ACCEPT-1"), persistedHistory.body());
            assertTrue(persistedHistory.body().contains("no payment was posted"), persistedHistory.body());
        } finally {
            stop(server);
        }
    }

    private static void verifyCoverage() throws IOException {
        if (!childCoverageEnabled()) return;
        ExecFileLoader data = new ExecFileLoader();
        data.load(Path.of("..", "erp-app", "target", "jacoco.exec").toFile());
        data.load(Path.of("target", "jacoco-it.exec").toFile());
        CoverageBuilder total = new CoverageBuilder();
        data.load(Path.of("..", "erp-crm", "target", "jacoco.exec").toFile());
        data.load(Path.of("..", "erp-catalog", "target", "jacoco.exec").toFile());
        data.load(Path.of("..", "erp-pricing", "target", "jacoco.exec").toFile());
        data.load(Path.of("..", "erp-accounting", "target", "jacoco.exec").toFile());
        data.load(Path.of("..", "erp-sales", "target", "jacoco.exec").toFile());
        data.load(Path.of("..", "erp-subscriptions", "target", "jacoco.exec").toFile());
        data.load(Path.of("..", "erp-storefront", "target", "jacoco.exec").toFile());
        for (String module : new String[]{"erp-app", "erp-platform", "erp-foundation", "erp-crm",
                "erp-catalog", "erp-pricing", "erp-accounting", "erp-sales", "erp-subscriptions",
                "erp-storefront"}) {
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

        CoverageBuilder crm = new CoverageBuilder();
        new Analyzer(data.getExecutionDataStore(), crm).analyzeAll(moduleJar("erp-crm").toFile());
        assertCoverage(crm.getBundle("crm").getLineCounter(), 0.90, "CRM line");
        assertCoverage(crm.getBundle("crm").getBranchCounter(), 0.85, "CRM branch");

        CoverageBuilder catalog = new CoverageBuilder();
        new Analyzer(data.getExecutionDataStore(), catalog).analyzeAll(moduleJar("erp-catalog").toFile());
        var catalogService = catalog.getClasses().stream()
                .filter(type -> type.getName().equals("org/kitchensink/erp/catalog/internal/JdbcCatalogService"))
                .findFirst().orElseThrow(() -> new AssertionError("Catalog service class was not measured"));
        assertCoverage(catalogService.getLineCounter(), 0.90, "Catalog service line");
        assertCoverage(catalogService.getBranchCounter(), 0.85, "Catalog service branch");

        CoverageBuilder pricing = new CoverageBuilder();
        new Analyzer(data.getExecutionDataStore(), pricing).analyzeAll(moduleJar("erp-pricing").toFile());
        var pricingService = pricing.getClasses().stream()
                .filter(type -> type.getName().equals("org/kitchensink/erp/pricing/internal/JdbcPricingService"))
                .findFirst().orElseThrow(() -> new AssertionError("Pricing service class was not measured"));
        assertCoverage(pricingService.getLineCounter(), 0.90, "Pricing service line");
        assertCoverage(pricingService.getBranchCounter(), 0.85, "Pricing service branch");

        CoverageBuilder subscriptions = new CoverageBuilder();
        new Analyzer(data.getExecutionDataStore(), subscriptions)
                .analyzeAll(moduleJar("erp-subscriptions").toFile());
        var subscriptionService = subscriptions.getClasses().stream()
                .filter(type -> type.getName()
                        .equals("org/kitchensink/erp/subscriptions/internal/JdbcSubscriptionService"))
                .findFirst().orElseThrow(() -> new AssertionError("Subscriptions service class was not measured"));
        assertCoverage(subscriptionService.getLineCounter(), 0.90, "Subscriptions service line");
        assertCoverage(subscriptionService.getBranchCounter(), 0.85, "Subscriptions service branch");
    }

    /** A partially matched transfer and statement remain reconcilable after a packaged restart. */
    @Test
    void treasuryPartialTransferReconciliationPersistsAcrossPackagedRestart() throws Exception {
        int port = reservePort();
        URI base = URI.create("http://127.0.0.1:" + port);
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(2)).build();
        Path log = temporary.resolve("treasury-reconciliation-server.log");
        Process server = start(port, log);
        String transferReference = "DIST-RECON-TRANSFER";
        String statementReference = "DIST-RECON-STATEMENT";
        String transferId;
        String statementId;
        URI reconciliationUri;
        try {
            HttpResponse<String> page = awaitServer(client, base, server);
            assertEquals(200, page.statusCode());
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(page.body())).statusCode());
            page = get(client, base);
            assertEquals(302, post(client, base.resolve("/fiscal-period"),
                    "name=FY30-DIST-RECON&startsOn=2030-01-01&endsOn=2030-12-31&_csrf="
                            + csrf(page.body())).statusCode());

            HttpResponse<String> treasuryPage = get(client, base.resolve("/treasury"));
            String bankId = idFromLocation(post(client, base.resolve("/treasury/accounts"),
                    "code=DIST-RECON-A&name=Distribution+Reconciliation+A&currency=EUR"
                            + "&ibanSimulated=SIMDISTRECON0001&_csrf=" + csrf(treasuryPage.body())),
                    "/treasury/accounts/");
            treasuryPage = get(client, base.resolve("/treasury"));
            String peerBankId = idFromLocation(post(client, base.resolve("/treasury/accounts"),
                    "code=DIST-RECON-B&name=Distribution+Reconciliation+B&currency=EUR"
                            + "&ibanSimulated=SIMDISTRECON0002&_csrf=" + csrf(treasuryPage.body())),
                    "/treasury/accounts/");

            HttpResponse<String> transferPage = get(client, base.resolve("/treasury/transfers"));
            String transferBody = "reference=" + transferReference + "&sourceKey=DIST-RECON-TRANSFER-KEY"
                    + "&fromBankAccountId=" + bankId + "&toBankAccountId=" + peerBankId
                    + "&fromAmount=10.00&toAmount=10.00&functionalFrom=10.00&functionalTo=10.00"
                    + "&transferDate=2030-06-15&_csrf=" + csrf(transferPage.body());
            transferId = idFromLocation(post(client, base.resolve("/treasury/transfers"), transferBody),
                    "/treasury/transfers/");
            assertEquals(transferId, idFromLocation(post(client, base.resolve("/treasury/transfers"), transferBody),
                    "/treasury/transfers/"));

            String csv = "bookingDate,valueDate,amount,currency,counterparty,reference,externalId\n"
                    + "2030-06-15,2030-06-15,-4.00,EUR,Counterparty," + transferReference
                    + ",DIST-RECON-EXT\n";
            String statementBody = "bankAccountId=" + bankId + "&statementReference=" + statementReference
                    + "&statementDate=2030-06-15&openingBalance=0.00&closingBalance=-4.00"
                    + "&csvContent=" + URLEncoder.encode(csv, java.nio.charset.StandardCharsets.UTF_8)
                    + "&sourceKey=DIST-RECON-STATEMENT-KEY&_csrf=" + csrf(treasuryPage.body());
            statementId = idFromLocation(post(client, base.resolve("/treasury/statements"), statementBody),
                    "/treasury/statements/");

            HttpResponse<String> statementPage = get(client, base.resolve("/treasury/statements/" + statementId));
            Matcher lineAction = Pattern.compile("action=\"/treasury/statements/" + Pattern.quote(statementId)
                    + "/lines/(\\d+)/match\"").matcher(statementPage.body());
            assertTrue(lineAction.find(), statementPage.body());
            String matchPath = "/treasury/statements/" + statementId + "/lines/" + lineAction.group(1) + "/match";
            assertEquals(302, post(client, base.resolve(matchPath), "targetType=TRANSFER_OUT&targetId="
                    + Long.MAX_VALUE + "&amount=4.00&_csrf=" + csrf(statementPage.body())).statusCode());
            statementPage = get(client, base.resolve("/treasury/statements/" + statementId));
            assertTrue(statementPage.body().contains("UNMATCHED"), statementPage.body());
            assertTrue(statementPage.body().contains("0.00"), statementPage.body());
            assertEquals(302, post(client, base.resolve(matchPath), "targetType=TRANSFER_OUT&targetId="
                    + transferId + "&amount=4.00&_csrf=" + csrf(statementPage.body())).statusCode());

            statementPage = get(client, base.resolve("/treasury/statements/" + statementId));
            assertTrue(statementPage.body().contains("MATCHED"), statementPage.body());
            assertTrue(statementPage.body().contains("4.00"), statementPage.body());
            reconciliationUri = base.resolve("/treasury/reconcile?bankAccountId=" + bankId
                    + "&asOf=2030-06-15");
            HttpResponse<String> report = get(client, reconciliationUri);
            assertTrue(report.body().contains("-4.00"), report.body());
            assertTrue(report.body().contains("TRANSFER_OUT #" + transferId + " 6.00 " + transferReference),
                    report.body());
        } finally {
            stop(server);
        }

        server = start(port, log);
        try {
            HttpResponse<String> restarted = awaitServer(client, base, server);
            assertEquals(200, restarted.statusCode());
            assertEquals(302, post(client, base.resolve("/persona"),
                    "persona=admin&_csrf=" + csrf(restarted.body())).statusCode());
            HttpResponse<String> statementPage = get(client, base.resolve("/treasury/statements/" + statementId));
            assertTrue(statementPage.body().contains(statementReference), statementPage.body());
            assertTrue(statementPage.body().contains("MATCHED"), statementPage.body());
            assertTrue(statementPage.body().contains("4.00"), statementPage.body());
            HttpResponse<String> report = get(client, reconciliationUri);
            assertEquals(200, report.statusCode());
            assertTrue(report.body().contains("-4.00"), report.body());
            assertTrue(report.body().contains("TRANSFER_OUT #" + transferId + " 6.00 " + transferReference),
                    report.body());
        } finally {
            stop(server);
        }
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
        return start(port, log, -1);
    }

    private Process start(int port, Path log, int smtpPort) throws IOException {
        return start(port, log, smtpPort, null);
    }

    private Process start(int port, Path log, int smtpPort, String sourceUrl) throws IOException {
        Path lib = Path.of("..", "erp-app", "target", "distribution", "lib").toAbsolutePath().normalize();
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        String database = "jdbc:h2:file:" + temporary.resolve("data/kitchensink").toAbsolutePath();
        var command = new ArrayList<String>();
        command.add(java.toString());
        command.addAll(childJvmArguments());
        if (appCdsEnabled()) command.add("-XX:SharedArchiveFile=" + appCdsArchive().toAbsolutePath());
        if (childCoverageEnabled()) {
            String agent = ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                    .filter(arg -> arg.startsWith("-javaagent:") && arg.contains("jacoco"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("JaCoCo agent is required"));
            String childAgent = agent.substring(0, agent.indexOf('=')) + "=destfile="
                    + temporary.resolve("jacoco-it.exec").toAbsolutePath()
                    + ",append=true,includes=" + CHILD_COVERAGE_INCLUDES;
            command.add(childAgent);
        }
        command.addAll(List.of("--add-modules", "ALL-MODULE-PATH", "--module-path", lib.toString(), "--module",
                "org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication",
                "--server.port=" + port, "--spring.datasource.url=" + database));
        if (smtpPort > 0) {
            command.add("--spring.mail.host=127.0.0.1");
            command.add("--spring.mail.port=" + smtpPort);
        }
        if (sourceUrl != null) {
            command.add("--erp.license.corresponding-source-url=" + sourceUrl);
        }
        Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        processLogs.put(process, log);
        processStartNanos.put(process, System.nanoTime());
        return process;
    }

    private static boolean childCoverageEnabled() {
        return Boolean.parseBoolean(System.getProperty("erp.distribution.child-jacoco", "true"));
    }

    private static boolean appCdsEnabled() {
        return Boolean.parseBoolean(System.getProperty("erp.distribution.app-cds", "false"));
    }

    private static Path appCdsArchive() {
        return Path.of("target", "distribution-app-cds.jsa");
    }

    private static void createAppCdsArchive() throws Exception {
        Path archive = appCdsArchive().toAbsolutePath();
        Path log = Path.of("target", "distribution-app-cds-training.log").toAbsolutePath();
        Files.deleteIfExists(archive);
        Files.deleteIfExists(log);
        int port;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            port = socket.getLocalPort();
        }
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Path lib = Path.of("..", "erp-app", "target", "distribution", "lib").toAbsolutePath().normalize();
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        command.addAll(childJvmArguments());
        command.add("-XX:ArchiveClassesAtExit=" + archive);
        command.addAll(List.of("--add-modules", "ALL-MODULE-PATH", "--module-path", lib.toString(), "--module",
                "org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication",
                "--server.port=" + port, "--spring.datasource.url=jdbc:h2:mem:distribution-cds-training"));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        boolean archiveCreated = false;
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
            URI base = URI.create("http://127.0.0.1:" + port);
            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            boolean ready = false;
            while (System.nanoTime() < deadline && process.isAlive()) {
                try {
                    get(client, base);
                    ready = true;
                    break;
                } catch (IOException ignored) {
                    Thread.sleep(100);
                }
            }
            if (!ready) {
                String details = Files.isRegularFile(log) ? Files.readString(log) : "No startup log available.";
                int start = Math.max(0, details.length() - 8_000);
                throw new IOException("AppCDS training application did not start.\n" + details.substring(start));
            }
        } finally {
            process.destroy();
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                if (!process.waitFor(10, TimeUnit.SECONDS)) {
                    throw new IOException("AppCDS training application did not stop.");
                }
            }
            archiveCreated = Files.isRegularFile(archive) && Files.size(archive) > 0;
        }
        if (!archiveCreated) {
            String details = Files.isRegularFile(log) ? Files.readString(log) : "No startup log available.";
            int start = Math.max(0, details.length() - 8_000);
            throw new IOException("AppCDS training application produced no archive.\n" + details.substring(start));
        }
    }

    private static List<String> childJvmArguments() {
        String arguments = System.getProperty("erp.distribution.child-jvm-args", "").trim();
        return arguments.isEmpty() ? List.of() : List.of(arguments.split("\\s+"));
    }

    private static void stop(Process server) throws InterruptedException {
        server.destroy();
        if (!server.waitFor(10, TimeUnit.SECONDS)) {
            server.destroyForcibly();
            assertTrue(server.waitFor(10, TimeUnit.SECONDS), "server did not stop");
        }
    }

    private HttpResponse<String> awaitServer(HttpClient client, URI uri, Process process) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline && process.isAlive()) {
            try {
                HttpResponse<String> response = get(client, uri);
                if (Boolean.getBoolean("erp.distribution.startup-diagnostics")) {
                    reportStartupDiagnostics(process);
                }
                return response;
            } catch (IOException ex) {
                new CountDownLatch(1).await(100, TimeUnit.MILLISECONDS);
            }
        }
        Path log = processLogs.get(process);
        String details = log != null && Files.isRegularFile(log) ? Files.readString(log) : "No startup log available.";
        int start = Math.max(0, details.length() - 8_000);
        fail("Server did not start; process alive: " + process.isAlive() + "; log: " + log
                + System.lineSeparator() + details.substring(start));
        return null;
    }

    private void reportStartupDiagnostics(Process process) throws IOException {
        Path log = processLogs.get(process);
        String details = log != null && Files.isRegularFile(log) ? Files.readString(log) : "No startup log available.";
        List<String> timingLines = details.lines().filter(line -> line.contains("[startuptime]")
                || line.contains("[module,load]") || line.startsWith("root ") || line.contains(" requires ")
                || line.contains("Starting KitchenSinkApplication") || line.contains("Started KitchenSinkApplication")
                || line.contains("FlywayExecutor") || line.contains("Successfully validated")
                || line.contains("Successfully applied") || line.contains("Migrating schema")).toList();
        long startNanos = processStartNanos.getOrDefault(process, System.nanoTime());
        System.out.println("DISTRIBUTION_STARTUP first-http-ms="
                + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos));
        timingLines.forEach(System.out::println);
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

    private static HttpResponse<String> postAfterBarrier(HttpClient client, URI uri, String body,
                                                           CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent reservation start was not released.");
        }
        return post(client, uri, body);
    }

    private static String csrf(String html) {
        Matcher matcher = CSRF.matcher(html);
        assertTrue(matcher.find(), "CSRF token missing");
        return URLEncoder.encode(matcher.group(1), StandardCharsets.UTF_8);
    }

    private static String contractField(String html, String label) {
        Matcher matcher = Pattern.compile("(?s)<dt class=\"col-sm-3\">" + Pattern.quote(label)
                        + "</dt>\\s*<dd class=\"col-sm-9\">([^<]*)</dd>")
                .matcher(html);
        assertTrue(matcher.find(), html);
        return matcher.group(1);
    }

    private static String lifecycleHistory(String html) {
        Matcher matcher = Pattern.compile("(?s)<h2>Lifecycle history</h2>(.*?)</section>").matcher(html);
        assertTrue(matcher.find(), html);
        return matcher.group(1).replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    }

    private static String persistedPreviewSection(String html) {
        Matcher matcher = Pattern.compile("(?s)<h3>Persisted billing previews</h3>(.*?)</section>").matcher(html);
        assertTrue(matcher.find(), html);
        return matcher.group(1);
    }

    private static List<String> scenarioScores(String html) {
        Matcher matcher = Pattern.compile("(?s)Base <strong>([^<]+)</strong> → stressed\\s*<strong>([^<]+)</strong>")
                .matcher(html);
        assertTrue(matcher.find(), html);
        return List.of(matcher.group(1), matcher.group(2));
    }

    private static void assertReturnedQuantity(String html, int lineNumber, String expected) {
        Matcher row = Pattern.compile("(?s)<tr data-line-number=\"" + lineNumber + "\">(.*?)</tr>")
                .matcher(html);
        assertTrue(row.find(), "Purchase-order line not found: " + lineNumber);
        Matcher returnedCell = Pattern.compile("<td data-field=\"returned\">([^<]*)</td>")
                .matcher(row.group(1));
        assertTrue(returnedCell.find(), "Returned cell not found for line " + lineNumber);
        assertEquals(expected, returnedCell.group(1));
    }

    private static void assertCurrentShipmentStatus(String html, String expected) {
        Matcher matcher = Pattern.compile("<p data-field=\"current-shipment-status\">([A-Z_]+) —")
                .matcher(html);
        assertTrue(matcher.find(), html);
        assertEquals(expected, matcher.group(1));
    }

    private static void assertOrderLineQuantities(String html, int lineNumber, String ordered, String reserved,
                                                  String shipped, String backorder) {
        Matcher row = Pattern.compile("(?s)<tr data-line-number=\"" + lineNumber + "\">(.*?)</tr>")
                .matcher(html);
        assertTrue(row.find(), html);
        assertOrderLineQuantity(row.group(1), "ordered", ordered);
        assertOrderLineQuantity(row.group(1), "reserved", reserved);
        assertOrderLineQuantity(row.group(1), "shipped", shipped);
        assertOrderLineQuantity(row.group(1), "backorder", backorder);
    }

    private static void assertOrderLineQuantity(String row, String field, String expected) {
        Matcher matcher = Pattern.compile("<td(?=[^>]*\\bdata-field=\"" + Pattern.quote(field)
                + "\")[^>]*>([^<]+)</td>").matcher(row);
        assertTrue(matcher.find(), "Missing order-line field " + field + ": " + row);
        assertEquals(expected, matcher.group(1).strip());
    }

    private static String idFromLocation(HttpResponse<String> response, String pathPrefix) {
        assertEquals(302, response.statusCode());
        URI location = URI.create(response.headers().firstValue("location").orElseThrow());
        Matcher matcher = Pattern.compile(Pattern.quote(pathPrefix) + "(\\d+)$").matcher(location.getPath());
        assertTrue(matcher.find(), location.toString());
        return matcher.group(1);
    }

    private static List<String> rateIds(String html) {
        ArrayList<String> ids = new ArrayList<>();
        Matcher matcher = Pattern.compile("name=\"rateId\" value=\"(\\d+)\"").matcher(html);
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return List.copyOf(ids);
    }

    private static String rateId(String html, String carrier, String service) {
        String label = Pattern.quote(carrier + " / " + service + ":");
        Matcher matcher = Pattern.compile("(?s)" + label
                + "[^<]*</span>.*?<input[^>]*name=\"rateId\"[^>]*value=\"(\\d+)\"")
                .matcher(html);
        assertTrue(matcher.find(), html);
        return matcher.group(1);
    }

    private static String optionId(String html, String selectId) {
        Matcher select = Pattern.compile("(?s)<select[^>]*id=\"" + Pattern.quote(selectId)
                + "\"[^>]*>(.*?)</select>").matcher(html);
        assertTrue(select.find(), "Select not found: " + selectId);
        Matcher option = Pattern.compile("value=\"(\\d+)\"").matcher(select.group(1));
        assertTrue(option.find(), "No option found in " + selectId);
        return option.group(1);
    }

    private static String optionId(String html, String selectId, String optionText) {
        Matcher select = Pattern.compile("(?s)<select[^>]*id=\"" + Pattern.quote(selectId)
                + "\"[^>]*>(.*?)</select>").matcher(html);
        assertTrue(select.find(), "Select not found: " + selectId);
        Matcher option = Pattern.compile("(?s)<option value=\"(\\d+)\"[^>]*>(.*?)</option>")
                .matcher(select.group(1));
        while (option.find()) {
            if (option.group(2).contains(optionText)) {
                return option.group(1);
            }
        }
        fail("No option containing " + optionText + " in " + selectId);
        return null;
    }
}
