// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Manufacturing planning calculations and production workflows. */
module org.kitchensink.erp.manufacturing {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.catalog;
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

    exports org.kitchensink.erp.manufacturing.api;
    exports org.kitchensink.erp.manufacturing.config;
    exports org.kitchensink.erp.manufacturing.loader to org.kitchensink.erp.demodata, spring.aop;
    opens org.kitchensink.erp.manufacturing.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.manufacturing.web to spring.core, spring.beans, spring.context, spring.expression,
            spring.web, spring.webmvc;
}