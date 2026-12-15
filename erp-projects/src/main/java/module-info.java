// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Projects, work breakdown and deterministic schedule management. */
module org.kitchensink.erp.projects {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.pricing;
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

    exports org.kitchensink.erp.projects.api;
    exports org.kitchensink.erp.projects.config;
    opens org.kitchensink.erp.projects.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.projects.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}
