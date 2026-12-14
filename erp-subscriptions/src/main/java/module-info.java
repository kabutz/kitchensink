// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Subscription plan, contract and renewal preview workflows. */
module org.kitchensink.erp.subscriptions {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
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

    exports org.kitchensink.erp.subscriptions.api;
    exports org.kitchensink.erp.subscriptions.config;
    opens org.kitchensink.erp.subscriptions.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.subscriptions.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}
