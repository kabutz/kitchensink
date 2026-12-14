// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Platform-owned organization and audit operations. */
module org.kitchensink.erp.platform {
    requires transitive org.kitchensink.erp.foundation;
    requires spring.context;
    requires spring.core;
    requires spring.beans;
    requires spring.jdbc;
    requires spring.tx;
    requires java.sql;

    exports org.kitchensink.erp.platform.api;
    exports org.kitchensink.erp.platform.config;
    opens org.kitchensink.erp.platform.internal to spring.core, spring.beans, spring.context;
}
