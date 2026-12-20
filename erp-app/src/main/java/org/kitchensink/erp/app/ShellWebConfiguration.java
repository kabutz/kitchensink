// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registers the shell bridge for validated navigation routes and Boot's error dispatch. */
@Configuration(proxyBeanMethods = false)
public class ShellWebConfiguration implements WebMvcConfigurer {
    private final ShellContextAssembler assembler;
    private final ShellContextInterceptor interceptor;

    /** Creates the web configuration.
     * @param assembler route metadata used to limit shell handling to registered page patterns
     */
    public ShellWebConfiguration(ShellContextAssembler assembler) {
        this.assembler = assembler;
        this.interceptor = new ShellContextInterceptor(assembler);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        List<String> patterns = new ArrayList<>(assembler.registeredPageRoutePatterns());
        patterns.add("/error");
        registry.addInterceptor(interceptor).addPathPatterns(patterns.toArray(String[]::new));
    }
}