// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Customer order, reservation and returns workflows. */
module org.kitchensink.erp.sales {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.pricing;
    requires org.kitchensink.erp.inventory;
    requires org.kitchensink.erp.quotations;
    requires spring.context;
    requires spring.beans;
    requires spring.core;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;
    requires java.sql;

    exports org.kitchensink.erp.sales.api;
    exports org.kitchensink.erp.sales.config;
    opens org.kitchensink.erp.sales.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.sales.web to spring.core, spring.beans, spring.context, spring.expression,
            spring.web, spring.webmvc;
}
