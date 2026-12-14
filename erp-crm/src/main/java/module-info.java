// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Customer and supplier relationship management use cases. */
module org.kitchensink.erp.crm {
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

    exports org.kitchensink.erp.crm.api;
    exports org.kitchensink.erp.crm.config;
    opens org.kitchensink.erp.crm.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.crm.web to spring.core, spring.beans, spring.context, spring.web;
}
