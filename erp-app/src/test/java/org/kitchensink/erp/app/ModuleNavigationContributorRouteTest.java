// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.ShellContext;
import org.kitchensink.erp.platform.api.StandalonePrintView;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies composed module navigation metadata against live MVC page mappings. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:module_navigation_routes;DB_CLOSE_DELAY=-1"
})
class ModuleNavigationContributorRouteTest {
    private static final Set<String> MODULES = Set.of(
            "catalog", "crm", "platform", "pricing", "quotations", "sales", "storefront", "subscriptions");

    @Autowired
    private List<ModuleNavigationContributor> contributors;

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private ShellContextAssembler assembler;

    @Autowired
    private PlatformService platform;

    /** Validates shell-enabled contributors, complete route registration and role filtering. */
    @Test
    void contributorsRegisterOnlyMappedPageRoutes() {
        List<ModuleNavigationContributor> shellContributors = contributors.stream()
                .filter(contributor -> contributor.navigationEntries().stream()
                        .anyMatch(entry -> MODULES.contains(entry.moduleId())))
                .toList();
        assertEquals(MODULES.size(), shellContributors.size());
        NavigationRegistry registry = new NavigationRegistry(shellContributors);
        Set<String> allDeclaredRoutes = contributors.stream()
                .flatMap(contributor -> contributor.navigationEntries().stream())
                .flatMap(entry -> entry.pageRoutePatterns().stream())
                .collect(Collectors.toSet());
        assertEquals(allDeclaredRoutes, new HashSet<>(assembler.registeredPageRoutePatterns()));
        List<NavigationEntry> administratorEntries = registry.navigationEntries(
                new Actor("admin", Actor.Role.ADMIN));
        List<String> originalShellAdministratorIds = administratorEntries.stream()
                .filter(entry -> MODULES.contains(entry.moduleId()))
                .map(NavigationEntry::id).toList();
        assertEquals(List.of("dashboard", "crm", "catalog", "pricing", "quotations", "sales", "storefront",
                "subscriptions", "settings", "entities", "personas", "audit", "attachments", "about"),
                originalShellAdministratorIds);
        List<NavigationEntry> viewerEntries = registry.navigationEntries(new Actor("viewer", Actor.Role.VIEWER));
        assertEquals(administratorEntries.stream().filter(entry -> entry.minimumRole() == Actor.Role.VIEWER)
                        .map(NavigationEntry::id).toList(),
                viewerEntries.stream().map(NavigationEntry::id).toList());
        assertEquals(List.of("dashboard", "crm", "catalog", "pricing", "quotations", "sales", "storefront",
                "subscriptions", "settings", "attachments", "about"),
                viewerEntries.stream().filter(entry -> MODULES.contains(entry.moduleId()))
                        .map(NavigationEntry::id).toList());
        assertEquals(MODULES, administratorEntries.stream().map(NavigationEntry::moduleId).collect(Collectors.toSet()));
        assertEquals("about", registry.entryForPageRoute("/about").orElseThrow().id());
        assertEquals("about", registry.entryForPageRoute("/ui-gallery").orElseThrow().id());

        Map<String, Set<String>> registeredRoutes = new HashMap<>();
        for (NavigationEntry entry : administratorEntries) {
            registeredRoutes.computeIfAbsent(entry.moduleId(), ignored -> new HashSet<>())
                    .addAll(entry.pageRoutePatterns());
        }
        Map<String, Set<String>> livePageRoutes = livePageRoutesByModule();
        assertEquals(livePageRoutes, registeredRoutes);
        for (NavigationEntry entry : administratorEntries) {
            assertTrue(livePageRoutes.get(entry.moduleId()).contains(entry.href()),
                    () -> "Landing route is not an implemented page: " + entry.href());
        }
    }

    @Test
    void allStandalonePrintHandlersCarryTheMarkerAndAreSkipped() {
        Set<String> expectedHandlers = Set.of(
                "ReportingController#printProjectMargin",
                "ReportingController#printFinancialDashboard",
                "ReportingController#printInventoryAging",
                "ReportingController#printOverdueBalances",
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
            if (!mapping.getMethodsCondition().getMethods().contains(RequestMethod.GET)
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

    private String moduleId(String packageName) {
        if (packageName.equals("org.kitchensink.erp.app")) {
            return "platform";
        }
        return MODULES.stream()
                .filter(module -> packageName.startsWith("org.kitchensink.erp." + module + "."))
                .findFirst()
                .orElse(null);
    }
}