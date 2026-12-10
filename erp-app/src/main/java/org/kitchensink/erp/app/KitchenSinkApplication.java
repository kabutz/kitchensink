// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Starts the local educational application.
 */
@SpringBootApplication
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class})
public class KitchenSinkApplication {
    /**
     * Constructs the application configuration.
     */
    public KitchenSinkApplication() {
    }

    /**
     * Starts Spring Boot.
     *
     * @param args command-line configuration overrides
     */
    public static void main(String[] args) {
        SpringApplication.run(KitchenSinkApplication.class, args);
    }

    /**
     * Checks first-party module identity and warns about non-loopback binding.
     * @param environment resolved application configuration
     * @return startup verification
     */
    @Bean
    public ApplicationRunner verifyRuntime(Environment environment) {
        return args -> {
            for (Class<?> type : new Class<?>[]{KitchenSinkApplication.class, Actor.class,
                    PlatformService.class, CrmService.class, CatalogService.class}) {
                if (!type.getModule().isNamed()) {
                    throw new IllegalStateException("Expected a named module for " + type.getName());
                }
                Module platform = PlatformService.class.getModule();
                Module crm = CrmService.class.getModule();
                Module catalog = CatalogService.class.getModule();
                if (!platform.canRead(Actor.class.getModule()) || platform.canRead(KitchenSinkApplication.class.getModule())
                        || !crm.canRead(PlatformService.class.getModule())
                        || !crm.canRead(Actor.class.getModule()) || crm.canRead(KitchenSinkApplication.class.getModule())
                        || !catalog.canRead(PlatformService.class.getModule())
                        || !catalog.canRead(Actor.class.getModule())
                        || catalog.canRead(KitchenSinkApplication.class.getModule())
                        || catalog.canRead(CrmService.class.getModule())) {
                    throw new IllegalStateException("Platform module dependency boundaries are invalid");
                }
                System.getLogger(KitchenSinkApplication.class.getName()).log(System.Logger.Level.INFO,
                        "Verified named module: {0}", type.getModule().getName());
            }
            String address = environment.getProperty("server.address", "127.0.0.1");
            if (!"127.0.0.1".equals(address)) {
                System.getLogger(KitchenSinkApplication.class.getName()).log(System.Logger.Level.WARNING,
                        "Non-default bind address {0}: demo personas are not authentication.", address);
            }
        };
    }
}
