// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Fixed-asset operational register and non-posting financial previews. */
module org.kitchensink.erp.assets {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.accounting;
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

    exports org.kitchensink.erp.assets.api;
    exports org.kitchensink.erp.assets.config;
    opens org.kitchensink.erp.assets.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.assets.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}