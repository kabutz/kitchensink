// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** Configures CSRF protection for the local demo's persona-based interface. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfiguration {
    /** Creates the local security configuration. */
    public SecurityConfiguration() {}

    /**
     * Allows access to the demo while retaining Spring Security's CSRF protection.
     * Role checks are enforced separately by the platform use cases.
     * @param http security builder
     * @return configured filter chain
     * @throws Exception if the filter chain cannot be configured
     */
    @Bean
    public SecurityFilterChain localDemoSecurity(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
    }
}
