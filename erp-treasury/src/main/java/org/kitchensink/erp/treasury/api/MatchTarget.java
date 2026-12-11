// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;

/** Portion of an open item to apply against statement line remainder(s). */
public record MatchTarget(MatchTargetType type, long id, BigDecimal amount) {}
