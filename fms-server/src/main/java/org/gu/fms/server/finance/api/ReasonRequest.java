package org.gu.fms.server.finance.api;

/** Body of an action that needs a reason: reversal, credit note, reopening. */
public record ReasonRequest(String reason) {
}
