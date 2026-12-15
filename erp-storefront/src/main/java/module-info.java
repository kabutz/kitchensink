// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Public-facing catalog, cart and simulated checkout workflows. */
module org.kitchensink.erp.storefront {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.pricing;
    requires org.kitchensink.erp.inventory;
    requires spring.context;
    requires spring.beans;
    requires spring.core;
    requires spring.expression;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;
    requires java.sql;

    exports org.kitchensink.erp.storefront.api;
    exports org.kitchensink.erp.storefront.config;
    opens org.kitchensink.erp.storefront.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.storefront.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}
