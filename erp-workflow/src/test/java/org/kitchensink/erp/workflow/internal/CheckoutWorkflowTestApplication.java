// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicReference;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.fulfillment.config.FulfillmentConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.quotations.config.QuotationConfiguration;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
import org.kitchensink.erp.sales.config.SalesConfiguration;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.kitchensink.erp.storefront.config.StorefrontConfiguration;
import org.kitchensink.erp.subscriptions.config.SubscriptionConfiguration;
import org.kitchensink.erp.treasury.config.TreasuryConfiguration;
import org.kitchensink.erp.workflow.config.WorkflowConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.util.ClassUtils;

/** Real-owner composition for the checkout handoff with Platform audit-failure injection. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, AccountingConfiguration.class, InventoryConfiguration.class,
        ProcurementConfiguration.class, QuotationConfiguration.class, SalesConfiguration.class,
        FulfillmentConfiguration.class, StorefrontConfiguration.class, ServiceConfiguration.class,
        ReceivablesConfiguration.class, PayablesConfiguration.class, TreasuryConfiguration.class,
        ProjectsConfiguration.class, WorkforceConfiguration.class, AssetsConfiguration.class,
        ManufacturingConfiguration.class, SubscriptionConfiguration.class, WorkflowConfiguration.class})
public class CheckoutWorkflowTestApplication {
    private static final AtomicReference<String> ARMED_AUDIT = new AtomicReference<>();

    /** Creates the integration-test application configuration. */
    public CheckoutWorkflowTestApplication() {}

    /** Fails after the matching Platform audit write has returned.
     * @param description exact audit description to fail after
     */
    static void failAfterAudit(String description) {
        ARMED_AUDIT.set(description);
    }

    /** Disarms any pending audit fault. */
    static void clearFault() {
        ARMED_AUDIT.set(null);
    }

    /** Wraps Platform so the test can fail after an audit insert within the caller's transaction.
     * @return fault-injecting Platform API post-processor
     */
    @Bean
    public static BeanPostProcessor faultInjectingPlatformAudit() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (!(bean instanceof PlatformService)) return bean;
                return Proxy.newProxyInstance(bean.getClass().getClassLoader(), ClassUtils.getAllInterfaces(bean),
                        (proxy, method, args) -> {
                            Object result;
                            try {
                                result = method.invoke(bean, args);
                            } catch (InvocationTargetException exception) {
                                throw exception.getCause();
                            }
                            String armed = ARMED_AUDIT.get();
                            if (armed != null && method.getName().equals("recordAuditEvent")
                                    && args.length > 1 && armed.equals(args[1])
                                    && ARMED_AUDIT.compareAndSet(armed, null)) {
                                throw new IllegalStateException("Injected failure after checkout audit.");
                            }
                            return result;
                        });
            }
        };
    }
}