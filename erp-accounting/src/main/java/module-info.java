// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Entity-scoped general ledger, journal posting, statements and close workflows. */
module org.kitchensink.erp.accounting {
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

    exports org.kitchensink.erp.accounting.api;
    exports org.kitchensink.erp.accounting.config;
    opens org.kitchensink.erp.accounting.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.accounting.web to spring.core, spring.beans, spring.context, spring.web, spring.webmvc;
}
