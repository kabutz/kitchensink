// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Service asset, maintenance, ticket and RMA workflows with warranty/SLA and non-posting estimate candidates. */
module org.kitchensink.erp.service {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.crm;
    requires transitive org.kitchensink.erp.inventory;
    requires org.kitchensink.erp.sales;
    requires org.kitchensink.erp.fulfillment;
    requires spring.context;
    requires spring.beans;
    requires spring.core;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.expression;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;
    requires java.sql;

    exports org.kitchensink.erp.service.api;
    exports org.kitchensink.erp.service.config;
    exports org.kitchensink.erp.service.loader to org.kitchensink.erp.demodata, spring.aop;
    opens org.kitchensink.erp.service.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.service.web to spring.core, spring.beans, spring.context, spring.expression,
            spring.web, spring.webmvc;
}