// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Entity-scoped product master data, compatibility and local catalogs. */
module org.kitchensink.erp.catalog {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires spring.context;
    requires spring.beans;
    requires spring.core;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;
    requires java.sql;

    exports org.kitchensink.erp.catalog.api;
    exports org.kitchensink.erp.catalog.config;
    opens org.kitchensink.erp.catalog.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.catalog.web to spring.core, spring.beans, spring.context, spring.web;
}
