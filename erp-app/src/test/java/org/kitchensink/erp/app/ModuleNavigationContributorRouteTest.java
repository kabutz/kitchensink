// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.ShellContext;
import org.kitchensink.erp.platform.api.StandalonePrintView;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.core.MethodParameter;
import org.springframework.ui.Model;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ValueConstants;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Verifies composed module navigation metadata against live MVC page mappings. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:module_navigation_routes;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class ModuleNavigationContributorRouteTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Set<String> MODULES = Set.of(
            "accounting", "assets", "catalog", "crm", "demo-data", "fulfillment", "inventory",
            "manufacturing", "payables", "platform", "pricing", "procurement", "projects", "quotations",
            "receivables", "reporting", "risk", "sales", "service", "storefront", "subscriptions",
            "treasury", "workforce");
    private static final Set<String> NAVIGATION_MODULES = Set.of(
            "accounting", "assets", "catalog", "crm", "demo-data", "fulfillment", "inventory",
            "manufacturing", "payables", "platform", "pricing", "procurement", "projects", "quality",
            "quotations", "receivables", "reporting", "risk", "sales", "service", "storefront",
            "subscriptions", "treasury", "workforce");
    private static final Set<String> POST_PAGE_HANDLERS = Set.of(
            "AssetsController#transfer", "AssetsController#disposal", "TreasuryController#previewStatement");
    private static final Set<String> STANDALONE_PRINT_TEMPLATES = Set.of(
            "quotations/proposal.html", "receivables/invoice-print.html",
            "reporting/project-margin-print.html", "reporting/financial-dashboard-print.html",
            "reporting/inventory-aging-print.html", "reporting/overdue-balances-print.html",
            "reporting/workforce-utilization-print.html", "reporting/service-sla-print.html",
            "reporting/procurement-spend-print.html", "reporting/quote-conversion-print.html",
            "reporting/manufacturing-yield-print.html", "reporting/sales-channel-customer-product-print.html",
            "reporting/recurring-revenue-print.html", "reporting/cash-conversion-cycle-print.html",
            "reporting/quality-defects-print.html", "reporting/inventory-turns-print.html");
    private static final Set<String> PARTIAL_TEMPLATES = Set.of("fulfillment/stock-effects.html");
    private static final Set<String> TEST_ONLY_TEMPLATES = Set.of("app/ui-component-rendering-test.html");
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @Autowired
    private List<ModuleNavigationContributor> contributors;

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void registeredPagePatternsResolveAndGetPagesRenderInTheirShell() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);
        String csrfToken = csrfToken(session);
        NavigationRegistry registry = new NavigationRegistry(contributors);

        for (NavigationEntry entry : registry.navigationEntries(new Actor("admin", Actor.Role.ADMIN))) {
            if (entry.availability() != NavigationAvailability.AVAILABLE) {
                continue;
            }
            for (String routePattern : entry.pageRoutePatterns()) {
                HandlerMethod handler = getPageHandler(routePattern);
                if (POST_PAGE_HANDLERS.contains(handlerKey(handler))) {
                    continue;
                }
                MockHttpServletRequestBuilder request = pageRequest(routePattern, handler, session, csrfToken);
                addRequiredParameters(request, handler);
                MvcResult result;
                try {
                    result = mockMvc.perform(request).andReturn();
                } catch (Exception failure) {
                    if (!isMissingResource(failure)) {
                        throw failure;
                    }
                    MvcResult error = mockMvc.perform(errorDispatch(samplePath(routePattern), routePattern,
                                    HttpStatus.NOT_FOUND.value(), session))
                            .andReturn();
                    assertMappedErrorShell(error, routePattern, HttpStatus.NOT_FOUND.value());
                    continue;
                }
                int status = result.getResponse().getStatus();
                String html = result.getResponse().getContentAsString();

                if (status >= 400) {
                    MvcResult error = mockMvc.perform(errorDispatch(samplePath(routePattern), routePattern,
                                    status, session))
                            .andReturn();
                    assertMappedErrorShell(error, routePattern, status);
                    continue;
                }
                assertTrue(status >= 200 && status < 300, routePattern + ": " + status + "\n" + html);
                assertTrue(html.contains("ks-app-shell"), routePattern + "\n" + html);
                assertFalse(html.contains("platform/fragments/module-header"), routePattern);
                Matcher primaryNavigation = Pattern.compile("(?s)<nav class=\"ks-primary-nav\".*?</nav>")
                        .matcher(html);
                assertTrue(primaryNavigation.find(), routePattern + "\n" + html);
                assertEquals(1, countOccurrences(primaryNavigation.group(), "aria-current=\"page\""), routePattern);
                assertNotNull(result.getModelAndView(), routePattern);
                ShellContext shell = (ShellContext) result.getModelAndView().getModel().get("shell");
                assertNotNull(shell, routePattern);
                assertEquals(entry.id(), shell.activeEntry().id(), routePattern);
                assertEquals(entry.moduleId(), shell.currentModule(), routePattern);
                assertEquals("admin", shell.actor().id(), routePattern);
            }
        }
    }


    @Test
    void assetReviewAndTreasuryPreviewPostViewsReceiveTheRealShellWithoutWrites() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        String familyCode = "NAVFAM-" + suffix;
        String categoryCode = "NAVCAT-" + suffix;
        String sku = "NAVSKU-" + suffix;
        String unitCode = "NAVUNIT-" + suffix;
        catalog.createFamily(ADMIN, 1, familyCode, "Navigation route test family");
        catalog.createCategory(ADMIN, 1, categoryCode, "Navigation route test category", null);
        catalog.createUnit(ADMIN, 1, unitCode, "Navigation route test unit", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, 1, sku, "Fictional navigation test press", familyCode,
                categoryCode, unitCode, TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long assetId = assets.registerAcquisition(ADMIN, 1, "NAV-AST-" + suffix, skuId, null,
                "NAV-SUPPLIER-DOC-" + suffix, LocalDate.of(2026, 1, 1), new BigDecimal("1200.00"),
                BigDecimal.ZERO, 60, DepreciationMethod.STRAIGHT_LINE, null, null, "NAV-ASSET-" + suffix);
        assets.activateAsset(ADMIN, 1, assetId, LocalDate.of(2026, 1, 1), "Activate route test asset");
        var depreciationPreview = assets.previewDepreciation(ADMIN, 1, assetId, LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 31), "NAV-DEPR-" + suffix);
        assets.approveDepreciationPreview(ADMIN, 1, depreciationPreview.id());
        long costCenterId = accounting.createCostCenter(ADMIN, 1, "NAV-CC-" + suffix,
                "Navigation route test center");
        long bankAccountId = treasury.createBankAccount(ADMIN, 1, "NAV-BANK-" + suffix,
                "Navigation route test bank", "EUR", "SIM-NAV-" + suffix);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);
        String csrfToken = csrfToken(session);
        int auditCountBeforeReview = platform.audit(ADMIN).size();

        MvcResult transferReview = mockMvc.perform(post("/assets/" + assetId + "/transfers").session(session)
                        .param("_csrf", csrfToken).param("targetCostCenterId", Long.toString(costCenterId))
                        .param("transferredOn", "2026-01-15").param("reason", "Review planned location change")
                        .param("idempotencyKey", "NAV-TRANSFER-" + suffix))
                .andReturn();
        assertRenderedPostPage(transferReview, "Transfer review", "assets");

        MvcResult disposalReview = mockMvc.perform(post("/assets/" + assetId + "/disposals").session(session)
                        .param("_csrf", csrfToken).param("disposedOn", "2026-01-31")
                        .param("proceeds", "0.00").param("reference", "NAV-DISPOSAL-" + suffix)
                        .param("reason", "Review planned zero-proceeds disposal")
                        .param("idempotencyKey", "NAV-DISPOSAL-KEY-" + suffix))
                .andReturn();
        assertRenderedPostPage(disposalReview, "Disposal review", "assets");

        String csv = "bookingDate,valueDate,amount,currency,counterparty,reference,externalId\n"
                + "2026-01-14,2026-01-15,-40.00,EUR,Bank,FEE-" + suffix + ",EXT-" + suffix + "\n";
        MvcResult statementPreview = mockMvc.perform(post("/treasury/statements/preview").session(session)
                        .param("_csrf", csrfToken).param("bankAccountId", Long.toString(bankAccountId))
                        .param("statementReference", "NAV-STMT-" + suffix).param("statementDate", "2026-01-31")
                        .param("openingBalance", "1000.00").param("closingBalance", "960.00")
                        .param("csvContent", csv).param("sourceKey", "NAV-STMT-KEY-" + suffix))
                .andReturn();
        assertRenderedPostPage(statementPreview, "Statement CSV preview", "treasury");

        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, 1, assetId).ledgerStatus());
        assertTrue(assets.transfers(ADMIN, 1, assetId).isEmpty());
        assertTrue(assets.ledgerPostings(ADMIN, 1, assetId).isEmpty());
        assertTrue(treasury.searchStatements(ADMIN, 1, bankAccountId, "", 0, 10).entries().isEmpty());
        assertEquals(auditCountBeforeReview, platform.audit(ADMIN).size());
    }

    private static void assertRenderedPostPage(MvcResult result, String heading, String moduleId) throws Exception {
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        String html = result.getResponse().getContentAsString();
        assertTrue(html.contains("ks-app-shell"), html);
        assertTrue(html.contains(heading), html);
        Matcher primaryNavigation = Pattern.compile("(?s)<nav class=\"ks-primary-nav\".*?</nav>").matcher(html);
        assertTrue(primaryNavigation.find(), html);
        assertEquals(1, countOccurrences(primaryNavigation.group(), "aria-current=\"page\""));
        assertNotNull(result.getModelAndView());
        ShellContext shell = (ShellContext) result.getModelAndView().getModel().get("shell");
        assertNotNull(shell);
        assertEquals(moduleId, shell.activeEntry().id());
    }

    @Test
    void unmappedErrorHasNoActiveShellEntry() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);

        MvcResult result = mockMvc.perform(errorDispatch("/missing-ui-route", null, 404, session)).andReturn();

        assertEquals(404, result.getResponse().getStatus());
        assertTrue(result.getResponse().getContentAsString().contains("ks-app-shell"));
        assertNotNull(result.getModelAndView());
        ShellContext shell = (ShellContext) result.getModelAndView().getModel().get("shell");
        assertNotNull(shell);
        assertNull(shell.activeEntry());
        Matcher primaryNavigation = Pattern.compile("(?s)<nav class=\"ks-primary-nav\".*?</nav>")
                .matcher(result.getResponse().getContentAsString());
        assertTrue(primaryNavigation.find());
        assertEquals(0, countOccurrences(primaryNavigation.group(), "aria-current=\"page\""));
    }

    @Test
    void errorWithoutSafeShellContextRemainsStandalone() {
        PlatformService unavailablePlatform = mock(PlatformService.class);
        when(unavailablePlatform.localActor("viewer"))
                .thenThrow(new IllegalArgumentException("Viewer persona is unavailable."));
        ShellContextInterceptor interceptor = new ShellContextInterceptor(
                new ShellContextAssembler(unavailablePlatform, contributors));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setDispatcherType(DispatcherType.ERROR);
        request.setRequestURI("/error");
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/assets/1");
        request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 500);
        request.setSession(new MockHttpSession());
        ModelAndView errorView = new ModelAndView("error-standalone");

        interceptor.postHandle(request, new MockHttpServletResponse(), null, errorView);

        assertEquals("error-standalone", errorView.getViewName());
        assertEquals("/assets/1", errorView.getModel().get("originalRequestUri"));
        assertEquals(500, errorView.getModel().get("originalStatus"));
        assertFalse(errorView.getModel().containsKey("shell"));
        assertFalse(errorView.getModel().containsKey("actor"));
        assertFalse(errorView.getModel().containsKey("selectedEntity"));
    }

    @Test
    void everyNormalNamespacedTemplateUsesTheSharedPageAndHasAModuleRoute() throws IOException {
        Resource[] templates = new PathMatchingResourcePatternResolver(getClass().getClassLoader())
                .getResources("classpath*:META-INF/kitchensink/templates/**/*.html");
        Map<String, Set<String>> livePageRoutes = livePageRoutesByModule();
        Set<String> scannedNamespaces = new HashSet<>();
        int pageTemplateCount = 0;

        for (Resource template : templates) {
            String path = templatePath(template);
            String markup;
            try (var input = template.getInputStream()) {
                markup = StreamUtils.copyToString(input, StandardCharsets.UTF_8);
            }
            assertFalse(markup.contains("platform/fragments/module-header"), path);
            if (path.equals("platform/layout.html") || path.startsWith("platform/fragments/")
                    || path.equals("app/error.html") || path.equals("error.html")
                    || path.equals("error-standalone.html")
                    || STANDALONE_PRINT_TEMPLATES.contains(path)
                    || PARTIAL_TEMPLATES.contains(path) || TEST_ONLY_TEMPLATES.contains(path)) {
                continue;
            }

            assertTrue(markup.contains("platform/layout :: page("), path);
            String namespace = path.substring(0, path.indexOf('/'));
            String moduleId = namespace.equals("app") ? "platform"
                    : namespace.equals("demodata") ? "demo-data" : namespace;
            assertTrue(livePageRoutes.containsKey(moduleId), path);
            assertFalse(livePageRoutes.get(moduleId).isEmpty(), path);
            scannedNamespaces.add(namespace);
            pageTemplateCount++;
        }

        assertTrue(pageTemplateCount >= 100, "Expected the complete module template inventory");
        assertTrue(scannedNamespaces.containsAll(Set.of("app", "accounting", "assets", "catalog", "crm",
                "demodata", "fulfillment", "inventory", "manufacturing", "payables", "pricing",
                "procurement", "projects", "quotations", "receivables", "reporting", "risk", "sales",
                "service", "storefront", "subscriptions", "treasury", "workforce")));
    }

    private HandlerMethod getPageHandler(String routePattern) {
        return handlerMapping.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getKey().getPatternValues().contains(routePattern))
                .filter(entry -> isLivePageRoute(entry.getKey(), entry.getValue()))
                .filter(entry -> entry.getKey().getMethodsCondition().getMethods().isEmpty()
                        || entry.getKey().getMethodsCondition().getMethods().contains(RequestMethod.GET)
                        || entry.getKey().getMethodsCondition().getMethods().contains(RequestMethod.POST)
                            && POST_PAGE_HANDLERS.contains(handlerKey(entry.getValue())))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No live GET handler for page route " + routePattern));
    }

    private static MockHttpServletRequestBuilder pageRequest(String routePattern, HandlerMethod handler,
                                                              MockHttpSession session, String csrfToken) {
        String path = samplePath(routePattern);
        if (POST_PAGE_HANDLERS.contains(handlerKey(handler))) {
            return post(path).session(session).param("_csrf", csrfToken);
        }
        return get(path).session(session);
    }

    private String csrfToken(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(get("/dashboard").session(session)).andReturn();
        Matcher matcher = CSRF.matcher(result.getResponse().getContentAsString());
        assertTrue(matcher.find(), result.getResponse().getContentAsString());
        return matcher.group(1);
    }

    private MockHttpServletRequestBuilder errorDispatch(String originalRequestUri, String originalPattern,
                                                         int statusCode, MockHttpSession session) {
        return get("/error").accept(MediaType.TEXT_HTML).session(session).with(request -> {
            request.setDispatcherType(DispatcherType.ERROR);
            request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, originalRequestUri);
            request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, statusCode);
            request.setAttribute(RequestDispatcher.ERROR_MESSAGE, "Mapped resource error");
            request.setAttribute(RequestDispatcher.ERROR_SERVLET_NAME, "dispatcherServlet");
            if (originalPattern != null) {
                request.setAttribute(ShellContextInterceptor.ORIGINAL_PATTERN_ATTRIBUTE, originalPattern);
            }
            return request;
        });
    }

    private void assertMappedErrorShell(MvcResult result, String routePattern, int expectedStatus) throws Exception {
        assertEquals(expectedStatus, result.getResponse().getStatus(), routePattern);
        String html = result.getResponse().getContentAsString();
        assertTrue(html.contains("ks-app-shell"), routePattern + "\n" + html);
        assertNotNull(result.getModelAndView(), routePattern);
        ShellContext shell = (ShellContext) result.getModelAndView().getModel().get("shell");
        assertNotNull(shell, routePattern);
        assertNotNull(shell.activeEntry(), routePattern);
        assertEquals(routePattern, shell.activeEntry().pageRoutePatterns().stream()
                .filter(pattern -> pattern.equals(routePattern)).findFirst().orElse(null), routePattern);
        Matcher primaryNavigation = Pattern.compile("(?s)<nav class=\"ks-primary-nav\".*?</nav>").matcher(html);
        assertTrue(primaryNavigation.find(), routePattern + "\n" + html);
        assertEquals(1, countOccurrences(primaryNavigation.group(), "aria-current=\"page\""), routePattern);
    }

    private static String samplePath(String routePattern) {
        return routePattern.replaceAll("\\{[^}/]+}", "1");
    }

    private static boolean isMissingResource(Throwable failure) {
        Throwable cause = failure;
        while (cause != null) {
            if (cause instanceof ResponseStatusException response
                    && response.getStatusCode() == HttpStatus.NOT_FOUND) {
                return true;
            }
            if (cause instanceof IllegalArgumentException
                    && cause.getMessage() != null
                    && (cause.getMessage().contains("does not exist") || cause.getMessage().contains("not found"))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private static void addRequiredParameters(MockHttpServletRequestBuilder request, HandlerMethod handler) {
        for (MethodParameter parameter : handler.getMethodParameters()) {
            RequestParam requestParam = parameter.getParameterAnnotation(RequestParam.class);
            if (requestParam == null || !requestParam.required()
                    || !ValueConstants.DEFAULT_NONE.equals(requestParam.defaultValue())) {
                continue;
            }
            String name = requestParam.name().isEmpty() ? requestParam.value() : requestParam.name();
            if (name.isEmpty()) {
                name = parameter.getParameterName();
            }
            if (name != null && !name.isBlank()) {
                request.param(name, sampleParameterValue(parameter.getParameterType(), name));
            }
        }
    }

    private static String sampleParameterValue(Class<?> type, String name) {
        if (type == LocalDate.class) {
            return "2026-06-30";
        }
        if (type == String.class) {
            String normalized = name.toLowerCase(Locale.ROOT);
            if (normalized.contains("csvcontent")) {
                return "Date,Description,Amount,Reference\n";
            }
            if (normalized.contains("text") || normalized.equals("q") || normalized.contains("search")) {
                return "";
            }
            if (normalized.contains("country")) {
                return "US";
            }
            return "E2E-1";
        }
        if (type == int.class || type == Integer.class) {
            return name.toLowerCase(Locale.ROOT).contains("page") ? "0" : "1";
        }
        if (type == long.class || type == Long.class) {
            return "1";
        }
        if (type == boolean.class || type == Boolean.class) {
            return "false";
        }
        if (type.isEnum()) {
            Object[] constants = type.getEnumConstants();
            return constants.length == 0 ? "" : constants[0].toString();
        }
        return "1";
    }

    private static String templatePath(Resource template) throws IOException {
        String location = template.getURL().toExternalForm();
        String root = "META-INF/kitchensink/templates/";
        int rootIndex = location.lastIndexOf(root);
        assertTrue(rootIndex >= 0, location);
        return location.substring(rootIndex + root.length());
    }

    private static int countOccurrences(String value, String fragment) {
        int count = 0;
        int offset = 0;
        while ((offset = value.indexOf(fragment, offset)) >= 0) {
            count++;
            offset += fragment.length();
        }
        return count;
    }

    @Autowired
    private ShellContextAssembler assembler;

    @Autowired
    private PlatformService platform;

    @Autowired
    private AccountingService accounting;

    @Autowired
    private AssetService assets;

    @Autowired
    private CatalogService catalog;

    @Autowired
    private TreasuryService treasury;

    /** Validates shell-enabled contributors, complete route registration and role filtering. */
    @Test
    void contributorsRegisterOnlyMappedPageRoutes() {
        Set<String> pageModules = pageModules();
        Set<String> navigationModules = navigationModules(pageModules);
        boolean workflowScreensAvailable = pageModules.contains("workflow");
        List<ModuleNavigationContributor> shellContributors = contributors.stream()
                .filter(contributor -> contributor.navigationEntries().stream()
                        .anyMatch(entry -> pageModules.contains(entry.moduleId())))
                .toList();
        assertEquals(pageModules.size(), shellContributors.size());
        Set<String> discoveredPostPages = postPageHandlerKeys();
        Set<String> unexpectedPostPages = new HashSet<>(discoveredPostPages);
        unexpectedPostPages.removeAll(POST_PAGE_HANDLERS);
        Set<String> missingPostPages = new HashSet<>(POST_PAGE_HANDLERS);
        missingPostPages.removeAll(discoveredPostPages);
        assertTrue(unexpectedPostPages.isEmpty(), "Unexpected POST model handlers: " + unexpectedPostPages);
        assertTrue(missingPostPages.isEmpty(), "Missing POST model handlers: " + missingPostPages);
        NavigationRegistry registry = new NavigationRegistry(contributors);
        Set<String> allDeclaredRoutes = contributors.stream()
                .flatMap(contributor -> contributor.navigationEntries().stream())
                .flatMap(entry -> entry.pageRoutePatterns().stream())
                .collect(Collectors.toSet());
        assertEquals(allDeclaredRoutes, new HashSet<>(assembler.registeredPageRoutePatterns()));
        List<NavigationEntry> administratorEntries = registry.navigationEntries(
                new Actor("admin", Actor.Role.ADMIN));
        List<String> administratorIds = administratorEntries.stream()
                .filter(entry -> navigationModules.contains(entry.moduleId()))
                .map(NavigationEntry::id).toList();
        List<String> expectedAdministratorIds = new ArrayList<>(List.of("dashboard", "crm", "catalog", "pricing",
                "quotations", "sales", "storefront", "subscriptions", "inventory", "procurement", "fulfillment",
                "manufacturing", "quality", "service", "receivables", "payables", "accounting", "reports",
                "treasury", "assets", "workforce", "projects", "risk", "reporting", "demo-data", "settings",
                "entities", "personas", "audit", "attachments", "about"));
        if (workflowScreensAvailable) {
            expectedAdministratorIds.add(expectedAdministratorIds.indexOf("reporting"), "workflow-jobs");
            NavigationEntry workflow = administratorEntries.stream()
                    .filter(entry -> entry.id().equals("workflow-jobs")).findFirst().orElseThrow();
            assertEquals("workflow", workflow.moduleId());
            assertEquals(NavigationGroup.MANAGEMENT, workflow.group());
            assertEquals(List.of("/workflow/jobs", "/workflow/jobs/{family}",
                    "/workflow/jobs/{family}/{jobId}"), workflow.pageRoutePatterns());
        }
        assertEquals(expectedAdministratorIds, administratorIds);
        List<NavigationEntry> viewerEntries = registry.navigationEntries(new Actor("viewer", Actor.Role.VIEWER));
        assertEquals(administratorEntries.stream().filter(entry -> entry.minimumRole() == Actor.Role.VIEWER)
                        .map(NavigationEntry::id).toList(),
                viewerEntries.stream().map(NavigationEntry::id).toList());
        assertEquals(List.of("dashboard", "crm", "catalog", "pricing", "quotations", "sales", "storefront",
                "subscriptions", "inventory", "procurement", "fulfillment", "manufacturing", "quality", "service",
                "receivables", "payables", "accounting", "reports", "treasury", "assets", "workforce", "projects",
                "risk", "settings", "attachments", "about"),
                viewerEntries.stream().filter(entry -> navigationModules.contains(entry.moduleId()))
                        .map(NavigationEntry::id).toList());
        assertEquals(navigationModules,
                administratorEntries.stream().map(NavigationEntry::moduleId).collect(Collectors.toSet()));
        NavigationEntry quality = administratorEntries.stream().filter(entry -> entry.id().equals("quality"))
                .findFirst().orElseThrow();
        assertEquals(NavigationAvailability.UNAVAILABLE, quality.availability());
        assertNull(quality.href());
        assertTrue(quality.pageRoutePatterns().isEmpty());
        assertEquals("about", registry.entryForPageRoute("/about").orElseThrow().id());
        assertEquals("about", registry.entryForPageRoute("/ui-gallery").orElseThrow().id());

        Map<String, Set<String>> registeredRoutes = new HashMap<>();
        for (NavigationEntry entry : administratorEntries) {
            registeredRoutes.computeIfAbsent(entry.moduleId(), ignored -> new HashSet<>())
                    .addAll(entry.pageRoutePatterns());
        }
        Map<String, Set<String>> livePageRoutes = livePageRoutesByModule();
        livePageRoutes.put("quality", Set.of());
        Set<String> routeModules = new HashSet<>(livePageRoutes.keySet());
        routeModules.addAll(registeredRoutes.keySet());
        for (String module : routeModules) {
            assertEquals(livePageRoutes.getOrDefault(module, Set.of()),
                    registeredRoutes.getOrDefault(module, Set.of()), "Page routes for " + module);
        }
        for (NavigationEntry entry : administratorEntries) {
            if (entry.availability() == NavigationAvailability.AVAILABLE) {
                assertTrue(livePageRoutes.get(entry.moduleId()).contains(entry.href()),
                        () -> "Landing route is not an implemented page: " + entry.href());
            } else {
                assertNull(entry.href(), entry.id());
                assertTrue(entry.pageRoutePatterns().isEmpty(), entry.id());
            }
        }
    }

    @Test
    void allStandalonePrintHandlersCarryTheMarkerAndAreSkipped() {
        Set<String> expectedHandlers = Set.of(
                "ReportingController#printProjectMargin",
                "ReportingController#printFinancialDashboard",
                "ReportingController#printInventoryAging",
                "ReportingController#printOverdueBalances",
                "ReportingController#printProcurementSpend",
                "ReportingController#printQuoteConversion",
                "ReportingController#printServiceSlaExposure",
                "ReportingController#printWorkforceUtilization",
                "ReportingController#printManufacturingYield",
                "ReportingController#printSalesChannelCustomerProduct",
                "ReportingController#printRecurringRevenue",
                "ReportingController#printCashConversionCycle",
                "ReportingController#printQualityDefects",
                "ReportingController#printInventoryTurns",
                "ReceivablesController#printInvoice",
                "QuotationController#proposal");
        List<HandlerMethod> printHandlers = handlerMapping.getHandlerMethods().values().stream()
                .filter(handler -> AnnotatedElementUtils.hasAnnotation(handler.getMethod(), StandalonePrintView.class))
                .toList();
        assertEquals(expectedHandlers, printHandlers.stream()
                .map(handler -> handler.getBeanType().getSimpleName() + "#" + handler.getMethod().getName())
                .collect(Collectors.toSet()));

        ShellContextInterceptor interceptor = new ShellContextInterceptor(assembler);
        for (HandlerMethod handler : printHandlers) {
            assertFalse(interceptor.isShellPage(handler, request("/print")),
                    () -> "Standalone handler was treated as a shell page: " + handler);
        }
    }

    @Test
    void interceptorSkipsBodiesResponsesCsvAndNonHtmlMappings() throws Exception {
        ShellContextInterceptor interceptor = new ShellContextInterceptor(assembler);
        InterceptorExamples examples = new InterceptorExamples();

        assertFalse(interceptor.isShellPage(new HandlerMethod(examples, "responseBody"), request("/body")));
        assertFalse(interceptor.isShellPage(new HandlerMethod(new RestControllerExamples(), "page"), request("/body")));
        assertFalse(interceptor.isShellPage(new HandlerMethod(examples, "responseEntity"), request("/entity")));
        assertFalse(interceptor.isShellPage(new HandlerMethod(examples, "page"), request("/download.csv")));

        MockHttpServletRequest csvMapping = request("/download");
        csvMapping.setAttribute(HandlerMapping.PRODUCIBLE_MEDIA_TYPES_ATTRIBUTE,
                Set.of(MediaType.valueOf("text/csv")));
        assertFalse(interceptor.isShellPage(new HandlerMethod(examples, "page"), csvMapping));
        assertTrue(interceptor.isShellPage(new HandlerMethod(examples, "page"), request("/dashboard")));
    }

    @Test
    void normalViewReceivesShellForExactRouteAndRedirectDoesNot() throws Exception {
        ShellContextInterceptor interceptor = new ShellContextInterceptor(assembler);
        InterceptorExamples examples = new InterceptorExamples();
        HandlerMethod handler = new HandlerMethod(examples, "page");
        MockHttpServletRequest request = request("/dashboard");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/dashboard");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "viewer");
        session.setAttribute("entityId", 1L);
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, handler));
        ModelAndView page = new ModelAndView("app/dashboard");
        interceptor.postHandle(request, response, handler, page);
        ShellContext shell = (ShellContext) page.getModel().get("shell");
        assertNotNull(shell);
        assertEquals(platform.localActor("viewer"), shell.actor());
        assertEquals("platform", shell.currentModule());
        assertEquals("dashboard", shell.activeEntry().id());

        MockHttpServletRequest redirectRequest = request("/dashboard");
        redirectRequest.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/dashboard");
        redirectRequest.setSession(session);
        assertTrue(interceptor.preHandle(redirectRequest, response, handler));
        ModelAndView redirect = new ModelAndView("redirect:/dashboard");
        interceptor.postHandle(redirectRequest, response, handler, redirect);
        assertFalse(redirect.getModel().containsKey("shell"));
    }

    @Test
    void errorDispatchUsesKnownPatternOrLeavesUnmapped404WithoutCurrentEntry() throws Exception {
        ShellContextInterceptor interceptor = new ShellContextInterceptor(assembler);
        InterceptorExamples examples = new InterceptorExamples();
        HandlerMethod handler = new HandlerMethod(examples, "page");
        MockHttpServletResponse response = new MockHttpServletResponse();

        MockHttpServletRequest unknownRequest = errorRequest("/missing-ui-route", 404);
        assertTrue(interceptor.preHandle(unknownRequest, response, handler));
        ModelAndView unknownError = new ModelAndView("error");
        interceptor.postHandle(unknownRequest, response, handler, unknownError);
        ShellContext unknownShell = (ShellContext) unknownError.getModel().get("shell");
        assertNull(unknownShell.activeEntry());
        assertNull(unknownShell.currentModule());
        assertEquals("/missing-ui-route", unknownError.getModel().get("originalRequestUri"));
        assertEquals(404, unknownError.getModel().get("originalStatus"));

        MockHttpServletRequest knownRequest = errorRequest("/dashboard", 400);
        knownRequest.setAttribute(ShellContextInterceptor.ORIGINAL_PATTERN_ATTRIBUTE, "/dashboard");
        assertTrue(interceptor.preHandle(knownRequest, response, handler));
        ModelAndView knownError = new ModelAndView("error");
        interceptor.postHandle(knownRequest, response, handler, knownError);
        ShellContext knownShell = (ShellContext) knownError.getModel().get("shell");
        assertEquals("dashboard", knownShell.activeEntry().id());
        assertEquals(400, knownError.getModel().get("originalStatus"));
    }

    @Test
    void selectionRecoveryPrecedesControllerActorAndPreservesNoticePrecedence() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "retired-persona");
        session.setAttribute("entityId", 999_999L);
        MockHttpServletRequest request = request("/dashboard");
        request.setSession(session);

        ShellContext shell = assembler.assemble(request, "/dashboard", false);

        assertEquals("viewer", session.getAttribute("persona"));
        assertEquals(1L, session.getAttribute("entityId"));
        assertEquals(platform.localActor("viewer"), shell.actor());
        assertEquals("The previously selected entity is no longer available; the default entity is selected.",
                shell.selectionNotice());

        MockHttpSession personaOnly = new MockHttpSession();
        personaOnly.setAttribute("persona", "retired-persona");
        MockHttpServletRequest personaRequest = request("/dashboard");
        personaRequest.setSession(personaOnly);
        ShellContext personaShell = assembler.assemble(personaRequest, "/dashboard", false);
        assertEquals("The previously selected persona is no longer available; Viewer is selected.",
                personaShell.selectionNotice());
        assertEquals("viewer", personaOnly.getAttribute("persona"));
        assertNull(personaOnly.getAttribute("entityId"));

        MockHttpSession defaults = new MockHttpSession();
        defaults.setAttribute("persona", 17);
        defaults.setAttribute("entityId", "invalid");
        MockHttpServletRequest defaultRequest = request("/dashboard");
        defaultRequest.setSession(defaults);
        ShellContext defaultShell = assembler.assemble(defaultRequest, "/dashboard", false);
        assertEquals("viewer", defaultShell.actor().id());
        assertNull(defaultShell.selectionNotice());
        assertEquals(17, defaults.getAttribute("persona"));
        assertEquals("invalid", defaults.getAttribute("entityId"));
    }

    @Test
    void pageRouteMatchingIsExactAndOnlyErrorMayHaveNoRoute() {
        MockHttpServletRequest request = request("/dashboard");
        request.setSession(new MockHttpSession());
        assertThrows(IllegalStateException.class, () -> assembler.assemble(request, "/dashboard/", false));

        ShellContext unknownError = assembler.assemble(request, null, true);
        assertNull(unknownError.activeEntry());
        assertNull(unknownError.currentModule());
    }

    private MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(uri);
        return request;
    }

    private MockHttpServletRequest errorRequest(String originalUri, int originalStatus) {
        MockHttpServletRequest request = request("/error");
        request.setDispatcherType(jakarta.servlet.DispatcherType.ERROR);
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/error");
        request.setAttribute(jakarta.servlet.RequestDispatcher.ERROR_REQUEST_URI, originalUri);
        request.setAttribute(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE, originalStatus);
        request.setSession(new MockHttpSession());
        return request;
    }

    static class InterceptorExamples {
        @ResponseBody
        public String responseBody() {
            return "response";
        }

        public ResponseEntity<String> responseEntity() {
            return ResponseEntity.ok("response");
        }

        public String page() {
            return "page";
        }
    }

    @RestController
    static class RestControllerExamples {
        public String page() {
            return "response";
        }
    }

    private Map<String, Set<String>> livePageRoutesByModule() {
        Map<String, Set<String>> routes = new HashMap<>();
        handlerMapping.getHandlerMethods().forEach((mapping, handler) -> {
            if (!isLivePageRoute(mapping, handler)
                    || !(handler.getMethod().getReturnType() == String.class
                            || ModelAndView.class.isAssignableFrom(handler.getMethod().getReturnType()))
                    || AnnotatedElementUtils.hasAnnotation(handler.getMethod(), ResponseBody.class)
                    || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), ResponseBody.class)
                    || AnnotatedElementUtils.hasAnnotation(handler.getMethod(), StandalonePrintView.class)
                    || mapping.getPatternValues().stream().anyMatch(pattern -> pattern.endsWith(".csv"))) {
                return;
            }
            if (!mapping.getProducesCondition().getProducibleMediaTypes().isEmpty()
                    && mapping.getProducesCondition().getProducibleMediaTypes().stream()
                            .noneMatch(type -> type.isCompatibleWith(MediaType.TEXT_HTML))) {
                return;
            }
            String moduleId = moduleId(handler.getBeanType().getPackageName());
            if (moduleId != null) {
                routes.computeIfAbsent(moduleId, ignored -> new HashSet<>()).addAll(mapping.getPatternValues());
            }
        });
        return routes;
    }

    private Set<String> postPageHandlerKeys() {
        return handlerMapping.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getKey().getMethodsCondition().getMethods().contains(RequestMethod.POST))
                .map(Map.Entry::getValue)
                .filter(handler -> (handler.getMethod().getReturnType() == String.class
                        || ModelAndView.class.isAssignableFrom(handler.getMethod().getReturnType()))
                        && POST_PAGE_HANDLERS.contains(handlerKey(handler))
                        && Arrays.stream(handler.getMethodParameters())
                                .anyMatch(parameter -> Model.class.isAssignableFrom(parameter.getParameterType()))
                        && !AnnotatedElementUtils.hasAnnotation(handler.getMethod(), ResponseBody.class)
                        && !AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), ResponseBody.class)
                        && !AnnotatedElementUtils.hasAnnotation(handler.getMethod(), StandalonePrintView.class))
                .map(ModuleNavigationContributorRouteTest::handlerKey)
                .collect(Collectors.toSet());
    }

    private boolean isLivePageRoute(org.springframework.web.servlet.mvc.method.RequestMappingInfo mapping,
                                    HandlerMethod handler) {
        boolean getPage = mapping.getMethodsCondition().getMethods().isEmpty()
                || mapping.getMethodsCondition().getMethods().contains(RequestMethod.GET);
        boolean postPage = mapping.getMethodsCondition().getMethods().contains(RequestMethod.POST)
                && POST_PAGE_HANDLERS.contains(handlerKey(handler));
        return (getPage || postPage)
                && (handler.getMethod().getReturnType() == String.class
                    || ModelAndView.class.isAssignableFrom(handler.getMethod().getReturnType()))
                && !AnnotatedElementUtils.hasAnnotation(handler.getMethod(), ResponseBody.class)
                && !AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), ResponseBody.class)
                && !AnnotatedElementUtils.hasAnnotation(handler.getMethod(), StandalonePrintView.class)
                && mapping.getPatternValues().stream().noneMatch(pattern -> pattern.endsWith(".csv"))
                && (mapping.getProducesCondition().getProducibleMediaTypes().isEmpty()
                    || mapping.getProducesCondition().getProducibleMediaTypes().stream()
                            .anyMatch(type -> type.isCompatibleWith(MediaType.TEXT_HTML)));
    }


    private static String handlerKey(HandlerMethod handler) {
        return handler.getBeanType().getSimpleName() + "#" + handler.getMethod().getName();
    }

    private Set<String> pageModules() {
        Set<String> modules = new HashSet<>(MODULES);
        boolean workflowScreensAvailable = contributors.stream()
                .flatMap(contributor -> contributor.navigationEntries().stream())
                .anyMatch(entry -> entry.id().equals("workflow-jobs") && entry.moduleId().equals("workflow"));
        if (workflowScreensAvailable) {
            modules.add("workflow");
        }
        return modules;
    }

    private Set<String> navigationModules(Set<String> pageModules) {
        Set<String> modules = new HashSet<>(NAVIGATION_MODULES);
        if (pageModules.contains("workflow")) {
            modules.add("workflow");
        }
        return modules;
    }

    private String moduleId(String packageName) {
        if (packageName.equals("org.kitchensink.erp.app")) {
            return "platform";
        }
        if (packageName.startsWith("org.kitchensink.erp.demodata.")) {
            return "demo-data";
        }
        Set<String> moduleIds = new HashSet<>(MODULES);
        moduleIds.add("workflow");
        return moduleIds.stream()
                .filter(module -> packageName.startsWith("org.kitchensink.erp." + module + "."))
                .findFirst()
                .orElse(null);
    }
}