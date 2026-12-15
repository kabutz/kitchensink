// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Local price books, quote simulation, tax and exchange-rate use cases. */
module org.kitchensink.erp.pricing {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.catalog;
    requires spring.context;
    requires spring.beans;
    requires spring.core;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;
    requires java.sql;

    exports org.kitchensink.erp.pricing.api;
    exports org.kitchensink.erp.pricing.config;
    opens org.kitchensink.erp.pricing.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.pricing.web to spring.core, spring.beans, spring.context, spring.web;
}
