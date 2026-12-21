// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.kitchensink.erp.platform.api.StandalonePrintView;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.ModelAndView;

/** Adds actor-scoped shell state only to registered HTML pages and safe error views. */
final class ShellContextInterceptor implements HandlerInterceptor {
    static final String ORIGINAL_PATTERN_ATTRIBUTE = ShellContextInterceptor.class.getName() + ".originalPattern";

    private final ShellContextAssembler assembler;

    ShellContextInterceptor(ShellContextAssembler assembler) {
        this.assembler = assembler;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        boolean errorDispatch = isErrorDispatch(request);
        if (!errorDispatch && request.getAttribute(ORIGINAL_PATTERN_ATTRIBUTE) == null) {
            Object routePattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            if (routePattern instanceof String pattern) {
                request.setAttribute(ORIGINAL_PATTERN_ATTRIBUTE, pattern);
            }
        }
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        if (errorDispatch) {
            if (!isShellPage(method, request)) {
                return true;
            }
            try {
                assembler.prepare(request);
            } catch (RuntimeException ex) {
                return true;
            }
            return true;
        }
        if (!isShellPage(method, request)) {
            return true;
        }
        if ("POST".equals(request.getMethod())
                && !assembler.hasResolvableEntitySelection(request.getSession())) {
            response.sendRedirect(request.getRequestURI());
            return false;
        }
        assembler.prepare(request);
        return true;
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler,
                           ModelAndView modelAndView) {
        if (modelAndView == null || !modelAndView.hasView() || modelAndView.getModelMap() == null) {
            return;
        }
        boolean errorDispatch = isErrorDispatch(request);
        if (handler instanceof HandlerMethod method && !isShellPage(method, request)) {
            return;
        }
        String viewName = modelAndView.getViewName();
        if (viewName == null || viewName.startsWith("redirect:") || viewName.startsWith("forward:")) {
            return;
        }

        if (errorDispatch) {
            Object originalRequestUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
            Object originalStatus = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
            if (originalRequestUri != null) {
                modelAndView.addObject("originalRequestUri", originalRequestUri);
            }
            if (originalStatus != null) {
                modelAndView.addObject("originalStatus", originalStatus);
            }
        }
        String routePattern = errorDispatch
                ? (String) request.getAttribute(ORIGINAL_PATTERN_ATTRIBUTE)
                : (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        try {
            modelAndView.addObject("shell", assembler.assemble(request, routePattern, errorDispatch));
        } catch (RuntimeException ex) {
            if (!errorDispatch) {
                throw ex;
            }
            return;
        }
    }

    boolean isShellPage(HandlerMethod handler, HttpServletRequest request) {
        Class<?> returnType = handler.getMethod().getReturnType();
        if (AnnotatedElementUtils.hasAnnotation(handler.getMethod(), ResponseBody.class)
                || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), ResponseBody.class)
                || ResponseEntity.class.isAssignableFrom(returnType)
                || AnnotatedElementUtils.hasAnnotation(handler.getMethod(), StandalonePrintView.class)
                || isCsvRequest(request)) {
            return false;
        }
        Object producibleTypes = request.getAttribute(HandlerMapping.PRODUCIBLE_MEDIA_TYPES_ATTRIBUTE);
        if (producibleTypes instanceof Set<?> types && !types.isEmpty()
                && types.stream().filter(MediaType.class::isInstance).map(MediaType.class::cast)
                        .noneMatch(type -> type.isCompatibleWith(MediaType.TEXT_HTML))) {
            return false;
        }
        return true;
    }

    private boolean isCsvRequest(HttpServletRequest request) {
        Object routePattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return request.getRequestURI().endsWith(".csv")
                || routePattern instanceof String pattern && pattern.endsWith(".csv");
    }

    private boolean isErrorDispatch(HttpServletRequest request) {
        Object routePattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return request.getDispatcherType() == DispatcherType.ERROR
                || "/error".equals(routePattern)
                || request.getRequestURI().endsWith("/error");
    }
}