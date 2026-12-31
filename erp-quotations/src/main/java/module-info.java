// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Customer quotation revisions, review and conversion eligibility. */
module org.kitchensink.erp.quotations {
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

    exports org.kitchensink.erp.quotations.api;
    exports org.kitchensink.erp.quotations.config;
    exports org.kitchensink.erp.quotations.loader to org.kitchensink.erp.demodata, spring.aop;
    opens org.kitchensink.erp.quotations.internal to spring.core, spring.beans, spring.context;
    // Thymeleaf SpEL needs access to revision-diff records in this non-exported web package.
    opens org.kitchensink.erp.quotations.web to spring.core, spring.beans, spring.context, spring.expression,
            spring.web, spring.webmvc;
}
